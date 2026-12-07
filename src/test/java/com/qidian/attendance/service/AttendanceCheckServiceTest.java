package com.qidian.attendance.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.qidian.attendance.client.FlowApiClient;
import com.qidian.attendance.config.FlowApiProperties;
import com.qidian.attendance.dto.AuditResponse;
import com.qidian.attendance.dto.CheckResponse;
import com.qidian.attendance.dto.CheckResult;
import com.qidian.attendance.dto.FlowDetailResponse;
import com.qidian.attendance.dto.PendingPageResponse;
import com.qidian.attendance.excel.AttendanceCardExcelReader;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AttendanceCheckServiceTest {

    private static final String IDCARD = "410928198611160088";

    private FlowApiClient client;
    private AttendanceCheckService service;

    @BeforeEach
    void setUp() {
        client = mock(FlowApiClient.class);
        FlowApiProperties props = new FlowApiProperties();
        props.setCorpid("test-corp");
        props.setMaxAuditCount(1);
        service = new AttendanceCheckService(client, props, new AttendanceCardExcelReader(), new ObjectMapper());
    }

    @Test
    void approvesOnlyOneFlowEvenWhenMultipleRowsPass() throws Exception {
        when(client.pendingPage(anyString(), anyString(), anyString())).thenReturn(pendingPage("work_attendance_card"));
        when(client.detail(anyString(), anyString(), anyString())).thenReturn(cardDetail("2026-10-01", "09:30"));
        when(client.handleAudit(anyString(), anyString(), anyString(), anyString())).thenReturn(auditOk());

        byte[] xlsx = excel(new String[]{"身份号码", "补卡日期", "补卡时间", "本次审核", "意见"}, new String[][]{
                {IDCARD, "2026-10-01", "09:30", "同意", ""},
                {IDCARD, "2026-10-01", "09:30", "同意", ""}
        });
        CheckResponse response = service.check(new ByteArrayInputStream(xlsx), "test.xlsx", "work_attendance_card", "Bearer test-token");

        assertEquals(2, response.passedRows);
        assertEquals(1, response.auditSuccessCount);
        verify(client, times(1)).handleAudit("task-1", "AGREE", "同意", "Bearer test-token");

        CheckResult.FlowCheck first = response.results.get(0).flows.get(0);
        assertEquals(true, first.auditSuccess);
        assertEquals("审批成功", first.auditMessage);

        CheckResult.FlowCheck second = response.results.get(1).flows.get(0);
        assertFalse(Boolean.TRUE.equals(second.auditSuccess));
        assertTrue(second.auditMessage.contains("未审批"));
    }

    @Test
    void doesNotApproveWhenValidationMismatches() throws Exception {
        when(client.pendingPage(anyString(), anyString(), anyString())).thenReturn(pendingPage("work_attendance_card"));
        when(client.detail(anyString(), anyString(), anyString())).thenReturn(cardDetail("2026-10-02", "09:30"));

        byte[] xlsx = excel(new String[]{"身份号码", "补卡日期", "补卡时间", "本次审核", "意见"},
                new String[][]{{IDCARD, "2026-10-01", "09:30", "同意", ""}});
        CheckResponse response = service.check(new ByteArrayInputStream(xlsx), "test.xlsx", "work_attendance_card", "Bearer test-token");

        assertEquals(1, response.mismatchRows);
        assertEquals(0, response.auditSuccessCount);
        assertEquals(CheckResult.STATUS_MISMATCH, response.results.get(0).status);
        verify(client, never()).handleAudit(anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void rejectsWithCommentFromExcel() throws Exception {
        when(client.pendingPage(anyString(), anyString(), anyString())).thenReturn(pendingPage("work_attendance_card"));
        when(client.detail(anyString(), anyString(), anyString())).thenReturn(cardDetail("2026-10-01", "09:30"));
        when(client.handleAudit(anyString(), anyString(), anyString(), anyString())).thenReturn(auditOk());

        byte[] xlsx = excel(new String[]{"身份号码", "补卡日期", "补卡时间", "本次审核", "意见"}, new String[][]{
                {IDCARD, "2026-10-01", "09:30", "拒绝", "补卡时间与打卡记录不符"}
        });
        CheckResponse response = service.check(new ByteArrayInputStream(xlsx), "test.xlsx", "work_attendance_card", "Bearer test-token");

        assertEquals(1, response.passedRows);
        assertEquals(1, response.auditSuccessCount);
        assertEquals("REJECT", response.results.get(0).auditType);
        assertEquals("补卡时间与打卡记录不符", response.results.get(0).auditComment);
        verify(client, times(1)).handleAudit("task-1", "REJECT", "补卡时间与打卡记录不符", "Bearer test-token");
    }

    @Test
    void approvesLeaveWhenStartAndEndTimeMatch() throws Exception {
        when(client.pendingPage(anyString(), anyString(), anyString())).thenReturn(pendingPage("ask_for_leave"));
        when(client.detail(anyString(), anyString(), anyString())).thenReturn(leaveDetail("2026-11-01 09:36", "2026-11-07 18:06"));
        when(client.handleAudit(anyString(), anyString(), anyString(), anyString())).thenReturn(auditOk());

        byte[] xlsx = excel(new String[]{"身份号码", "请假开始时间", "请假结束时间", "本次审核", "意见"}, new String[][]{
                {IDCARD, "2026-11-01 09:36", "2026-11-07 18:06", "同意", ""}
        });
        CheckResponse response = service.check(new ByteArrayInputStream(xlsx), "test.xlsx", "ask_for_leave", "Bearer test-token");

        assertEquals("ask_for_leave", response.flowType);
        assertEquals(1, response.passedRows);
        assertEquals(1, response.auditSuccessCount);
        assertEquals("请假开始时间", response.results.get(0).field1Label);
        assertEquals("请假结束时间", response.results.get(0).field2Label);
        verify(client, times(1)).handleAudit("task-1", "AGREE", "同意", "Bearer test-token");
    }

    @Test
    void approvesLeaveWhenHalfDayMarkerMatches() throws Exception {
        when(client.pendingPage(anyString(), anyString(), anyString())).thenReturn(pendingPage("ask_for_leave"));
        when(client.detail(anyString(), anyString(), anyString()))
                .thenReturn(leaveHalfDayDetail("2026-11-01", "AM", "2026-11-07", "PM"));
        when(client.handleAudit(anyString(), anyString(), anyString(), anyString())).thenReturn(auditOk());

        byte[] xlsx = excel(new String[]{"身份号码", "请假开始时间", "请假结束时间", "本次审核", "意见"}, new String[][]{
                {IDCARD, "2026-11-01 上午", "2026-11-07 下午", "同意", ""}
        });
        CheckResponse response = service.check(new ByteArrayInputStream(xlsx), "test.xlsx", "ask_for_leave", "Bearer test-token");

        assertEquals(1, response.passedRows);
        assertEquals(1, response.auditSuccessCount);
        verify(client, times(1)).handleAudit("task-1", "AGREE", "同意", "Bearer test-token");
    }

    @Test
    void doesNotApproveLeaveWhenHalfDayMarkerMismatches() throws Exception {
        when(client.pendingPage(anyString(), anyString(), anyString())).thenReturn(pendingPage("ask_for_leave"));
        when(client.detail(anyString(), anyString(), anyString()))
                .thenReturn(leaveHalfDayDetail("2026-11-01", "AM", "2026-11-07", "PM"));

        byte[] xlsx = excel(new String[]{"身份号码", "请假开始时间", "请假结束时间", "本次审核", "意见"}, new String[][]{
                {IDCARD, "2026-11-01 上午", "2026-11-07 上午", "同意", ""}
        });
        CheckResponse response = service.check(new ByteArrayInputStream(xlsx), "test.xlsx", "ask_for_leave", "Bearer test-token");

        assertEquals(1, response.mismatchRows);
        assertTrue(response.results.get(0).reasons.stream()
                .anyMatch(x -> x.contains("请假结束时间不一致") && x.contains("2026-11-07 下午")));
        verify(client, never()).handleAudit(anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void doesNotApproveLeaveWhenEndTimeMismatches() throws Exception {
        when(client.pendingPage(anyString(), anyString(), anyString())).thenReturn(pendingPage("ask_for_leave"));
        when(client.detail(anyString(), anyString(), anyString())).thenReturn(leaveDetail("2026-11-01 09:36", "2026-11-07 18:06"));

        byte[] xlsx = excel(new String[]{"身份号码", "请假开始时间", "请假结束时间", "本次审核", "意见"}, new String[][]{
                {IDCARD, "2026-11-01 09:36", "2026-11-08 18:06", "同意", ""}
        });
        CheckResponse response = service.check(new ByteArrayInputStream(xlsx), "test.xlsx", "ask_for_leave", "Bearer test-token");

        assertEquals(1, response.mismatchRows);
        assertEquals(CheckResult.STATUS_MISMATCH, response.results.get(0).status);
        assertTrue(response.results.get(0).reasons.stream()
                .anyMatch(x -> x.contains("请假结束时间不一致") && x.contains("2026-11-08 18:06")));
        verify(client, never()).handleAudit(anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void reportsProgressForEachRow() throws Exception {
        when(client.pendingPage(anyString(), anyString(), anyString())).thenReturn(pendingPage("work_attendance_card"));
        when(client.detail(anyString(), anyString(), anyString())).thenReturn(cardDetail("2026-10-01", "09:30"));
        when(client.handleAudit(anyString(), anyString(), anyString(), anyString())).thenReturn(auditOk());

        byte[] xlsx = excel(new String[]{"身份号码", "补卡日期", "补卡时间", "本次审核", "意见"}, new String[][]{
                {IDCARD, "2026-10-01", "09:30", "同意", ""},
                {IDCARD, "2026-10-01", "09:30", "同意", ""}
        });
        java.util.List<Integer> processed = new java.util.ArrayList<>();
        java.util.List<String> currentIds = new java.util.ArrayList<>();
        int[] parsedTotal = {0};

        service.check(new ByteArrayInputStream(xlsx), "test.xlsx", "work_attendance_card", "Bearer test-token",
                new CheckProgressListener() {
                    @Override
                    public void onParsed(int total) {
                        parsedTotal[0] = total;
                    }

                    @Override
                    public void onRow(int done, int total, String currentIdcard) {
                        processed.add(done);
                        currentIds.add(currentIdcard);
                    }
                });

        assertEquals(2, parsedTotal[0]);
        assertEquals(java.util.Arrays.asList(0, 1, 2), processed);
        assertEquals(java.util.Arrays.asList(IDCARD, IDCARD, null), currentIds);
    }

    @Test
    void rejectsUnsupportedFlowType() throws Exception {
        byte[] xlsx = excel(new String[]{"身份号码", "补卡日期", "补卡时间"}, new String[][]{{IDCARD, "2026-10-01", "09:30"}});

        try {
            service.check(new ByteArrayInputStream(xlsx), "test.xlsx", "unknown_type", "Bearer test-token");
        } catch (IllegalArgumentException e) {
            assertTrue(e.getMessage().contains("不支持的流程类型"));
            verify(client, never()).pendingPage(anyString(), anyString(), anyString());
            return;
        }
        throw new AssertionError("应抛出 IllegalArgumentException");
    }

    private PendingPageResponse pendingPage(String formType) {
        PendingPageResponse response = new PendingPageResponse();
        response.Code = 1;
        response.Data = new PendingPageResponse.PendingData();
        PendingPageResponse.PendingItem item = new PendingPageResponse.PendingItem();
        item.id = "flow-1";
        item.taskId = "task-1";
        item.title = "测试发起的流程";
        item.formType = formType;
        response.Data.DataList = java.util.Collections.singletonList(item);
        response.Data.TotalCount = 1;
        return response;
    }

    private FlowDetailResponse cardDetail(String date, String time) {
        return detail("work_attendance_card",
                "{\"date\":\"" + date + "\",\"cardReplacementTimetext\":[\"" + time + "\"]}");
    }

    private FlowDetailResponse leaveDetail(String startTime, String endTime) {
        return detail("ask_for_leave",
                "{\"startTime\":\"" + startTime + "\",\"endTime\":\"" + endTime + "\"}");
    }

    private FlowDetailResponse leaveHalfDayDetail(String startDate, String startHm, String endDate, String endHm) {
        return detail("ask_for_leave",
                "{\"startTime\":\"" + startDate + "\",\"startTimehm\":\"" + startHm
                        + "\",\"endTime\":\"" + endDate + "\",\"endTimehm\":\"" + endHm + "\"}");
    }

    private FlowDetailResponse detail(String formType, String formJson) {
        FlowDetailResponse response = new FlowDetailResponse();
        response.Code = 1;
        response.Data = new FlowDetailResponse.DetailData();
        response.Data.processBasic = new FlowDetailResponse.ProcessBasic();
        response.Data.processBasic.id = "flow-1";
        response.Data.processBasic.taskId = "task-1";
        response.Data.processBasic.title = "测试发起的流程";
        response.Data.processBasic.formType = formType;
        response.Data.processBasic.formJson = formJson;
        response.Data.processBasic.creator = new FlowDetailResponse.Creator();
        response.Data.processBasic.creator.name = "测试";
        response.Data.processBasic.creator.idcard = IDCARD;
        return response;
    }

    private AuditResponse auditOk() {
        AuditResponse response = new AuditResponse();
        response.Code = 1;
        response.Msg = "操作成功";
        return response;
    }

    private byte[] excel(String[] header, String[][] rows) {
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Sheet1");
            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < header.length; i++) {
                headerRow.createCell(i).setCellValue(header[i]);
            }
            for (int i = 0; i < rows.length; i++) {
                Row row = sheet.createRow(i + 1);
                for (int j = 0; j < rows[i].length; j++) {
                    row.createCell(j).setCellValue(rows[i][j]);
                }
            }
            workbook.write(out);
            return out.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
