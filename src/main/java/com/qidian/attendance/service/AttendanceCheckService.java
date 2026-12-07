package com.qidian.attendance.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.qidian.attendance.client.FlowApiClient;
import com.qidian.attendance.client.FlowApiException;
import com.qidian.attendance.config.FlowApiProperties;
import com.qidian.attendance.dto.AttendanceCardRow;
import com.qidian.attendance.dto.AuditResponse;
import com.qidian.attendance.dto.CheckResponse;
import com.qidian.attendance.dto.CheckResult;
import com.qidian.attendance.dto.FlowDetailResponse;
import com.qidian.attendance.dto.FlowType;
import com.qidian.attendance.dto.PendingPageResponse;
import com.qidian.attendance.excel.AttendanceCardExcelReader;
import com.qidian.attendance.util.DateTimeNormalizer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Service
public class AttendanceCheckService {

    private static final Logger log = LoggerFactory.getLogger(AttendanceCheckService.class);

    private final FlowApiClient flowApiClient;
    private final FlowApiProperties props;
    private final AttendanceCardExcelReader excelReader;
    private final ObjectMapper objectMapper;

    public AttendanceCheckService(FlowApiClient flowApiClient,
                                  FlowApiProperties props,
                                  AttendanceCardExcelReader excelReader,
                                  ObjectMapper objectMapper) {
        this.flowApiClient = flowApiClient;
        this.props = props;
        this.excelReader = excelReader;
        this.objectMapper = objectMapper;
    }

    public CheckResponse check(InputStream excel, String fileName, String formTypeCode,
                               String authorization) throws IOException {
        return check(excel, fileName, formTypeCode, authorization, CheckProgressListener.NOOP);
    }

    public CheckResponse check(InputStream excel, String fileName, String formTypeCode,
                               String authorization, CheckProgressListener listener) throws IOException {
        FlowType flowType = FlowType.fromCode(formTypeCode);
        if (flowType == null) {
            throw new IllegalArgumentException("不支持的流程类型: " + formTypeCode);
        }
        List<AttendanceCardRow> rows = excelReader.read(excel, flowType);
        listener.onParsed(rows.size());
        log.info("Excel [{}] 解析完成，流程类型={}，共 {} 条有效数据",
                fileName, flowType.name, rows.size());

        CheckResponse response = new CheckResponse();
        response.fileName = fileName;
        response.flowType = flowType.code;
        response.checkedAt = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        response.totalRows = rows.size();

        int remaining = Math.max(0, props.getMaxAuditCount());
        for (int i = 0; i < rows.size(); i++) {
            AttendanceCardRow row = rows.get(i);
            listener.onRow(i, rows.size(), row.idcard);
            CheckResult result = checkRow(row, flowType, authorization);
            response.results.add(result);

            if (CheckResult.STATUS_PASS.equals(result.status)) {
                response.passedRows++;
                remaining = auditResult(result, authorization, remaining, response);
            } else if (CheckResult.STATUS_NOT_FOUND.equals(result.status)) {
                response.notFoundRows++;
            } else {
                response.mismatchRows++;
            }
        }
        listener.onRow(rows.size(), rows.size(), null);

        log.info("校验完成：流程类型={}，总 {} 条，通过 {} 条，验证不一致 {} 条，未查询到 {} 条，审批成功 {} 条",
                flowType.name, response.totalRows, response.passedRows, response.mismatchRows,
                response.notFoundRows, response.auditSuccessCount);
        return response;
    }

    private int auditResult(CheckResult result, String authorization, int remaining, CheckResponse response) {
        int maxAudit = Math.max(0, props.getMaxAuditCount());

        for (CheckResult.FlowCheck flow : result.flows) {
            if (!flow.passed) {
                continue;
            }
            if (remaining <= 0) {
                flow.auditMessage = "未审批（单次最多审批 " + maxAudit + " 条）";
                continue;
            }
            remaining--;
            try {
                AuditResponse audit = flowApiClient.handleAudit(
                        flow.taskId, result.auditType, result.auditComment, authorization);
                if (audit.Code == 1) {
                    flow.auditSuccess = true;
                    flow.auditMessage = "审批成功";
                    response.auditSuccessCount++;
                    log.info("第 {} 行 身份证={} taskId={} 审批成功（{}）: {}",
                            result.rowNum, result.idcard, flow.taskId, auditTypeText(result.auditType), audit.Msg);
                } else {
                    flow.auditSuccess = false;
                    flow.auditMessage = "审批失败: Code=" + audit.Code + ", Msg=" + audit.Msg;
                    log.warn("第 {} 行 身份证={} taskId={} 审批失败（{}）: Code={}, Msg={}",
                            result.rowNum, result.idcard, flow.taskId, auditTypeText(result.auditType),
                            audit.Code, audit.Msg);
                }
            } catch (FlowApiException e) {
                flow.auditSuccess = false;
                flow.auditMessage = "审批失败: " + e.getMessage();
                log.warn("第 {} 行 身份证={} taskId={} 审批失败（{}）: {}",
                        result.rowNum, result.idcard, flow.taskId, auditTypeText(result.auditType), e.getMessage());
            }
        }

        List<String> auditParts = new ArrayList<>();
        for (CheckResult.FlowCheck flow : result.flows) {
            if (flow.auditMessage != null) {
                auditParts.add(flow.auditMessage);
            }
        }
        if (!auditParts.isEmpty()) {
            result.auditMessage = String.join("；", auditParts);
        }
        return remaining;
    }

    private CheckResult checkRow(AttendanceCardRow row, FlowType flowType, String authorization) {
        CheckResult result = new CheckResult();
        result.rowNum = row.rowNum;
        result.idcard = row.idcard;
        result.flowType = flowType.code;
        result.field1Label = flowType.field1Label;
        result.field2Label = flowType.field2Label;
        result.field1 = row.field1;
        result.field2 = row.field2;
        result.auditType = row.auditType;
        result.auditComment = row.auditComment;

        PendingPageResponse pending;
        try {
            pending = flowApiClient.pendingPage(row.idcard, flowType.code, authorization);
        } catch (FlowApiException e) {
            result.reasons.add(mismatchPrefix(row, flowType) + "接口异常: " + e.getMessage());
            result.applyStatus(CheckResult.STATUS_MISMATCH, "查询待审批流程异常，无法完成校验");
            log.warn("第 {} 行 {}", row.rowNum, result.reasons.get(0));
            return result;
        }

        if (pending.Code != 1) {
            result.reasons.add(mismatchPrefix(row, flowType) + "待审批查询失败: Code=" + pending.Code + ", Msg=" + pending.Msg);
            result.applyStatus(CheckResult.STATUS_MISMATCH, "查询待审批流程失败，无法完成校验");
            log.warn("第 {} 行 {}", row.rowNum, result.reasons.get(0));
            return result;
        }

        List<PendingPageResponse.PendingItem> items = pending.Data == null || pending.Data.DataList == null
                ? Collections.emptyList()
                : pending.Data.DataList;

        if (items.isEmpty()) {
            result.applyStatus(CheckResult.STATUS_NOT_FOUND, "未查询到待审批" + flowType.name + "流程");
            log.info("第 {} 行 身份证={} {}={} {}={} -> 未查询到",
                    row.rowNum, row.idcard, flowType.field1Label, row.field1, flowType.field2Label, row.field2);
            return result;
        }

        for (PendingPageResponse.PendingItem item : items) {
            CheckResult.FlowCheck flowCheck = checkFlow(item, row, flowType, authorization);
            result.flows.add(flowCheck);
            log.info("第 {} 行 身份证={} {}", row.rowNum, row.idcard, flowCheck.toSummary());
        }

        boolean anyPassed = result.flows.stream().anyMatch(flow -> flow.passed);
        if (anyPassed) {
            result.applyStatus(CheckResult.STATUS_PASS, "校验通过");
        } else {
            for (CheckResult.FlowCheck flow : result.flows) {
                String detail = flow.messages.isEmpty() ? "校验未通过" : String.join("；", flow.messages);
                result.reasons.add(mismatchPrefix(row, flowType) + "流程 " + flow.flowId + "：" + detail);
            }
            result.applyStatus(CheckResult.STATUS_MISMATCH, "存在待审批" + flowType.name + "流程，但校验不一致");
            log.info("第 {} 行 身份证={} {}={} -> 验证不一致: {}",
                    row.rowNum, row.idcard, flowType.field1Label, row.field1, String.join(" | ", result.reasons));
        }
        return result;
    }

    private String mismatchPrefix(AttendanceCardRow row, FlowType flowType) {
        return "身份证 " + row.idcard + "，" + flowType.field1Label + " " + row.field1 + "：";
    }

    private String auditTypeText(String auditType) {
        return AttendanceCardRow.AUDIT_REJECT.equals(auditType) ? "拒绝" : "同意";
    }

    private CheckResult.FlowCheck checkFlow(PendingPageResponse.PendingItem item, AttendanceCardRow row,
                                            FlowType flowType, String authorization) {
        CheckResult.FlowCheck check = new CheckResult.FlowCheck();
        check.flowId = item.id;
        check.taskId = item.taskId;
        check.title = item.title;

        FlowDetailResponse detail;
        try {
            detail = flowApiClient.detail(item.id, item.taskId, authorization);
        } catch (FlowApiException e) {
            check.messages.add(e.getMessage());
            return check;
        }

        if (detail.Code != 1) {
            check.messages.add("详情查询失败: Code=" + detail.Code + ", Msg=" + detail.Msg);
            return check;
        }
        if (detail.Data == null || detail.Data.processBasic == null) {
            check.messages.add("详情返回缺少 processBasic");
            return check;
        }

        FlowDetailResponse.ProcessBasic basic = detail.Data.processBasic;
        if (basic.title != null) {
            check.title = basic.title;
        }
        check.formType = basic.formType;
        check.formTypeMatched = flowType.code.equals(basic.formType);
        if (!check.formTypeMatched) {
            check.messages.add("formType 不一致: 期望=" + flowType.code + ", 实际=" + basic.formType);
        }

        if (basic.creator == null) {
            check.messages.add("详情返回缺少 processBasic.creator");
            return check;
        }
        check.creatorName = basic.creator.name;
        check.creatorIdcard = basic.creator.idcard;
        check.idcardMatched = row.idcard.equals(basic.creator.idcard == null ? "" : basic.creator.idcard.trim());
        if (!check.idcardMatched) {
            check.messages.add("身份证不一致: keyword=" + row.idcard + ", creator.idcard=" + basic.creator.idcard);
        }

        if (basic.formJson == null || basic.formJson.trim().isEmpty()) {
            check.messages.add("formJson 为空");
        } else {
            try {
                FlowDetailResponse.FormJson form = objectMapper.readValue(basic.formJson, FlowDetailResponse.FormJson.class);
                if (flowType == FlowType.ASK_FOR_LEAVE) {
                    check.formField1 = DateTimeNormalizer.normalizeLeaveTime(form.startTime, form.startTimehm);
                    check.formField2 = DateTimeNormalizer.normalizeLeaveTime(form.endTime, form.endTimehm);
                } else {
                    check.formField1 = DateTimeNormalizer.normalizeDate(form.date);
                    check.formField2 = DateTimeNormalizer.normalizeTimeList(form.cardReplacementTimetext);
                }
                check.field1Matched = check.formField1.equals(row.field1);
                check.field2Matched = check.formField2.equals(row.field2);
                if (!check.field1Matched) {
                    check.messages.add(flowType.field1Label + "不一致: Excel=" + row.field1
                            + ", 流程=" + check.formField1);
                }
                if (!check.field2Matched) {
                    check.messages.add(flowType.field2Label + "不一致: Excel=" + row.field2
                            + ", 流程=" + check.formField2);
                }
            } catch (IOException e) {
                check.messages.add("formJson 解析失败: " + e.getMessage());
            }
        }

        check.passed = check.idcardMatched && check.formTypeMatched
                && check.field1Matched && check.field2Matched;
        return check;
    }
}
