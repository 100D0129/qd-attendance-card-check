package com.qidian.attendance.service;

import com.qidian.attendance.dto.CheckProgressResponse;
import com.qidian.attendance.dto.CheckResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Component
public class CheckTaskManager {

    private static final Logger log = LoggerFactory.getLogger(CheckTaskManager.class);
    private static final long KEEP_FINISHED_MILLIS = 60 * 60 * 1000L;
    private static final int MAX_TASKS = 30;

    private final AttendanceCheckService checkService;
    private final Map<String, TaskState> tasks = new ConcurrentHashMap<>();
    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "attendance-check");
        thread.setDaemon(true);
        return thread;
    });

    public CheckTaskManager(AttendanceCheckService checkService) {
        this.checkService = checkService;
    }

    public String submit(Path excelFile, String fileName, String formType, String authorization) {
        cleanup();
        TaskState state = new TaskState(UUID.randomUUID().toString());
        tasks.put(state.taskId, state);
        executor.submit(() -> run(state, excelFile, fileName, formType, authorization));
        return state.taskId;
    }

    public SseEmitter subscribe(String taskId) {
        TaskState state = tasks.get(taskId);
        if (state == null) {
            throw new IllegalArgumentException("任务不存在或已过期，请重新上传");
        }
        SseEmitter emitter = new SseEmitter(0L);
        emitter.onCompletion(() -> state.emitters.remove(emitter));
        emitter.onTimeout(() -> state.emitters.remove(emitter));
        emitter.onError(e -> state.emitters.remove(emitter));
        state.emitters.add(emitter);

        if (CheckProgressResponse.STATUS_DONE.equals(state.status)) {
            try {
                emitter.send(event("done", state.toView()));
                emitter.complete();
            } catch (IOException | IllegalStateException e) {
                state.emitters.remove(emitter);
            }
        } else if (CheckProgressResponse.STATUS_FAILED.equals(state.status)) {
            try {
                emitter.send(event("failed", state.toView()));
                emitter.complete();
            } catch (IOException | IllegalStateException e) {
                state.emitters.remove(emitter);
            }
        } else {
            try {
                emitter.send(event("progress", state.toView()));
            } catch (IOException | IllegalStateException e) {
                state.emitters.remove(emitter);
            }
        }
        return emitter;
    }

    private void run(TaskState state, Path excelFile, String fileName, String formType, String authorization) {
        state.status = CheckProgressResponse.STATUS_RUNNING;
        state.startedAt = System.currentTimeMillis();
        state.updatedAt = state.startedAt;
        log.info("校验任务 {} 开始：文件={}，流程类型={}", state.taskId, fileName, formType);
        try (InputStream in = Files.newInputStream(excelFile)) {
            CheckResponse result = checkService.check(in, fileName, formType, authorization, new CheckProgressListener() {
                @Override
                public void onParsed(int total) {
                    state.total = total;
                    state.updatedAt = System.currentTimeMillis();
                    broadcastProgress(state);
                }

                @Override
                public void onRow(int processed, int total, String currentIdcard) {
                    state.processed = processed;
                    state.total = total;
                    state.currentIdcard = currentIdcard;
                    state.updatedAt = System.currentTimeMillis();
                    broadcastProgress(state);
                }
            });
            state.result = result;
            state.processed = result.totalRows;
            state.total = result.totalRows;
            state.currentIdcard = null;
            state.status = CheckProgressResponse.STATUS_DONE;
            state.updatedAt = System.currentTimeMillis();
            log.info("校验任务 {} 完成：共 {} 条，用时 {} 秒", state.taskId, result.totalRows,
                    Math.round((state.updatedAt - state.startedAt) / 1000.0));
            broadcast(state, "done", state.toView());
        } catch (Exception e) {
            state.status = CheckProgressResponse.STATUS_FAILED;
            state.message = e.getMessage() == null ? e.toString() : e.getMessage();
            state.updatedAt = System.currentTimeMillis();
            log.warn("校验任务 {} 失败：{}", state.taskId, state.message, e);
            broadcast(state, "failed", state.toView());
        } finally {
            try {
                Files.deleteIfExists(excelFile);
            } catch (IOException e) {
                log.debug("删除临时文件失败: {}", excelFile, e);
            }
        }
    }

    private void broadcastProgress(TaskState state) {
        broadcast(state, "progress", state.toView());
    }

    private void broadcast(TaskState state, String eventName, CheckProgressResponse payload) {
        for (SseEmitter emitter : state.emitters) {
            try {
                emitter.send(event(eventName, payload));
            } catch (IOException | IllegalStateException e) {
                state.emitters.remove(emitter);
            }
        }
        if ("done".equals(eventName) || "failed".equals(eventName)) {
            for (SseEmitter emitter : state.emitters) {
                try {
                    emitter.complete();
                } catch (Exception ignore) {
                }
                state.emitters.remove(emitter);
            }
        }
    }

    private SseEmitter.SseEventBuilder event(String name, CheckProgressResponse payload) {
        return SseEmitter.event().name(name).data(payload);
    }

    private void cleanup() {
        long now = System.currentTimeMillis();
        tasks.values().removeIf(state -> {
            boolean finished = CheckProgressResponse.STATUS_DONE.equals(state.status)
                    || CheckProgressResponse.STATUS_FAILED.equals(state.status);
            return finished && now - state.updatedAt > KEEP_FINISHED_MILLIS;
        });
        if (tasks.size() < MAX_TASKS) {
            return;
        }
        tasks.values().stream()
                .filter(state -> CheckProgressResponse.STATUS_DONE.equals(state.status)
                        || CheckProgressResponse.STATUS_FAILED.equals(state.status))
                .sorted(Comparator.comparingLong(state -> state.updatedAt))
                .limit(tasks.size() - MAX_TASKS + 1L)
                .forEach(state -> tasks.remove(state.taskId));
    }

    private static class TaskState {
        final String taskId;
        final CopyOnWriteArrayList<SseEmitter> emitters = new CopyOnWriteArrayList<>();
        volatile String status = CheckProgressResponse.STATUS_QUEUED;
        volatile int total;
        volatile int processed;
        volatile String currentIdcard;
        volatile long startedAt;
        volatile long updatedAt = System.currentTimeMillis();
        volatile String message;
        volatile CheckResponse result;

        TaskState(String taskId) {
            this.taskId = taskId;
        }

        CheckProgressResponse toView() {
            CheckProgressResponse view = new CheckProgressResponse();
            view.taskId = taskId;
            view.status = status;
            view.total = total;
            view.processed = processed;
            view.currentIdcard = currentIdcard;
            view.message = message;
            view.startedAt = startedAt;
            boolean finished = CheckProgressResponse.STATUS_DONE.equals(status)
                    || CheckProgressResponse.STATUS_FAILED.equals(status);
            long end = finished ? updatedAt : System.currentTimeMillis();
            view.elapsedMillis = startedAt == 0 ? 0 : Math.max(0, end - startedAt);
            if (!finished && processed > 0 && total > processed && view.elapsedMillis > 0) {
                view.etaMillis = (long) ((double) view.elapsedMillis / processed * (total - processed));
            }
            if (CheckProgressResponse.STATUS_DONE.equals(status)) {
                view.result = result;
            }
            return view;
        }
    }
}
