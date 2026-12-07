package com.qidian.attendance.excel;

import com.qidian.attendance.dto.CheckResponse;
import com.qidian.attendance.dto.CheckResult;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class ResultExcelWriterTest {

    @Test
    void exportsAllStatusesAndEnablesAutoFilter() throws Exception {
        CheckResponse data = new CheckResponse();
        data.fileName = "test.xlsx";
        data.flowType = "work_attendance_card";
        data.results.add(row("补卡日期", "补卡时间", 2, CheckResult.STATUS_PASS, true, "审批成功"));
        data.results.add(row("补卡日期", "补卡时间", 3, CheckResult.STATUS_PASS, false, null));
        CheckResult mismatch = row("补卡日期", "补卡时间", 4, CheckResult.STATUS_MISMATCH, false, null);
        mismatch.reasons.add("身份证 123，补卡日期 2026-10-01：补卡时间不一致");
        data.results.add(mismatch);
        data.results.add(row("补卡日期", "补卡时间", 5, CheckResult.STATUS_NOT_FOUND, false, null));

        byte[] bytes = new ResultExcelWriter().write(data);

        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            Sheet sheet = workbook.getSheet("校验结果");
            assertNotNull(sheet);

            Row header = sheet.getRow(0);
            assertEquals("补卡日期", header.getCell(2).getStringCellValue());
            assertEquals("补卡时间", header.getCell(3).getStringCellValue());
            assertEquals("最终状态", header.getCell(4).getStringCellValue());
            assertEquals("审核动作", header.getCell(5).getStringCellValue());
            assertEquals("审核意见", header.getCell(6).getStringCellValue());
            assertEquals("校验结果", header.getCell(7).getStringCellValue());
            assertEquals("审批结果", header.getCell(8).getStringCellValue());
            assertEquals("流程补卡日期", header.getCell(14).getStringCellValue());
            assertEquals("流程补卡时间", header.getCell(15).getStringCellValue());

            assertEquals("审批成功", sheet.getRow(1).getCell(4).getStringCellValue());
            assertEquals("通过", sheet.getRow(2).getCell(4).getStringCellValue());
            assertEquals("验证不一致", sheet.getRow(3).getCell(4).getStringCellValue());
            assertEquals("未查询到", sheet.getRow(4).getCell(4).getStringCellValue());

            assertEquals("同意", sheet.getRow(1).getCell(5).getStringCellValue());
            assertEquals("同意", sheet.getRow(1).getCell(6).getStringCellValue());
            assertEquals("拒绝", sheet.getRow(3).getCell(5).getStringCellValue());
            assertEquals("补卡时间不一致", sheet.getRow(3).getCell(6).getStringCellValue());

            assertEquals("审批成功", sheet.getRow(1).getCell(8).getStringCellValue());
            assertEquals("-", sheet.getRow(2).getCell(8).getStringCellValue());
            assertEquals("身份证 123，补卡日期 2026-10-01：补卡时间不一致", sheet.getRow(3).getCell(9).getStringCellValue());
            assertEquals("2026-10-01", sheet.getRow(1).getCell(14).getStringCellValue());
            assertEquals("09:30", sheet.getRow(1).getCell(15).getStringCellValue());

            assertEquals("A1:P5", ((org.apache.poi.xssf.usermodel.XSSFSheet) sheet).getCTWorksheet().getAutoFilter().getRef());
        }
    }

    @Test
    void usesLeaveHeadersWhenFlowTypeIsLeave() throws Exception {
        CheckResponse data = new CheckResponse();
        data.fileName = "leave.xlsx";
        data.flowType = "ask_for_leave";
        data.results.add(row("请假开始时间", "请假结束时间", 2, CheckResult.STATUS_PASS, true, "审批成功"));

        byte[] bytes = new ResultExcelWriter().write(data);

        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            Sheet sheet = workbook.getSheet("校验结果");
            assertNotNull(sheet);

            Row header = sheet.getRow(0);
            assertEquals("请假开始时间", header.getCell(2).getStringCellValue());
            assertEquals("请假结束时间", header.getCell(3).getStringCellValue());
            assertEquals("流程请假开始时间", header.getCell(14).getStringCellValue());
            assertEquals("流程请假结束时间", header.getCell(15).getStringCellValue());

            assertEquals("A1:P2", ((org.apache.poi.xssf.usermodel.XSSFSheet) sheet).getCTWorksheet().getAutoFilter().getRef());
        }
    }

    private CheckResult row(String label1, String label2, int rowNum, String status, boolean approved, String auditMessage) {
        CheckResult result = new CheckResult();
        result.rowNum = rowNum;
        result.idcard = "410928198611160088";
        result.flowType = "work_attendance_card";
        result.field1Label = label1;
        result.field2Label = label2;
        result.field1 = "2026-10-01";
        result.field2 = "09:30";
        result.applyStatus(status, status);
        result.auditMessage = auditMessage;
        result.auditType = CheckResult.STATUS_PASS.equals(status) ? "AGREE" : "REJECT";
        result.auditComment = CheckResult.STATUS_PASS.equals(status) ? "同意" : "补卡时间不一致";

        CheckResult.FlowCheck flow = new CheckResult.FlowCheck();
        flow.flowId = "flow-" + rowNum;
        flow.taskId = "task-" + rowNum;
        flow.title = "测试发起的流程";
        flow.formType = "work_attendance_card";
        flow.creatorName = "测试";
        flow.creatorIdcard = result.idcard;
        flow.formField1 = result.field1;
        flow.formField2 = result.field2;
        flow.passed = CheckResult.STATUS_PASS.equals(status);
        if (approved) {
            flow.auditSuccess = true;
        }
        result.flows.add(flow);
        return result;
    }
}
