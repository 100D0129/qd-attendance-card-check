package com.qidian.attendance.web;

import com.qidian.attendance.dto.CheckResponse;
import com.qidian.attendance.dto.FlowType;
import com.qidian.attendance.excel.ResultExcelWriter;
import com.qidian.attendance.service.CheckTaskManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.io.InputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/attendance")
public class AttendanceCheckController {

    private static final Logger log = LoggerFactory.getLogger(AttendanceCheckController.class);

    private final CheckTaskManager taskManager;
    private final ResultExcelWriter excelWriter;

    public AttendanceCheckController(CheckTaskManager taskManager, ResultExcelWriter excelWriter) {
        this.taskManager = taskManager;
        this.excelWriter = excelWriter;
    }

    @PostMapping(value = "/check", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Map<String, String>> check(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "formType", required = false) String formType,
            @RequestHeader(value = "X-Flow-Authorization", required = false) String authorization) throws IOException {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("请上传 Excel 文件");
        }
        if (formType == null || formType.trim().isEmpty()) {
            throw new IllegalArgumentException("请选择流程类型");
        }
        if (FlowType.fromCode(formType) == null) {
            throw new IllegalArgumentException("不支持的流程类型: " + formType);
        }
        if (authorization == null || authorization.trim().isEmpty()) {
            throw new IllegalArgumentException("请先在页面填写 Authorization");
        }
        String fileName = file.getOriginalFilename() == null ? "" : file.getOriginalFilename();
        Path temp = Files.createTempFile("qd-check-", ".xlsx");
        try (InputStream in = file.getInputStream()) {
            Files.copy(in, temp, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            Files.deleteIfExists(temp);
            throw e;
        }
        log.info("收到上传文件: [{}]，流程类型={}，大小 {} 字节", fileName, formType, file.getSize());
        String taskId = taskManager.submit(temp, fileName, formType, authorization);

        Map<String, String> body = new LinkedHashMap<>();
        body.put("taskId", taskId);
        return ResponseEntity.accepted().body(body);
    }

    @GetMapping(value = "/check/{taskId}/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter events(@PathVariable("taskId") String taskId) {
        return taskManager.subscribe(taskId);
    }

    @PostMapping(value = "/export", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<byte[]> export(@RequestBody CheckResponse data) throws IOException {
        if (data == null || data.results == null || data.results.isEmpty()) {
            throw new IllegalArgumentException("没有可导出的校验结果");
        }
        byte[] bytes = excelWriter.write(data);
        String prefix = "ask_for_leave".equals(data.flowType) ? "请假校验结果" : "补卡校验结果";
        String fileName = prefix + "_" + LocalDateTime.now()
                .format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss")) + ".xlsx";
        String encoded = URLEncoder.encode(fileName, StandardCharsets.UTF_8).replace("+", "%20");
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + encoded)
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .contentLength(bytes.length)
                .body(bytes);
    }
}
