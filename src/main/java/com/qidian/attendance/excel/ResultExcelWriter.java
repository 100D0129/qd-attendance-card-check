package com.qidian.attendance.excel;

import com.qidian.attendance.dto.CheckResponse;
import com.qidian.attendance.dto.CheckResult;
import com.qidian.attendance.dto.FlowType;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFColor;
import org.apache.poi.xssf.usermodel.XSSFFont;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.stream.Collectors;

@Component
public class ResultExcelWriter {

    public static final String STATUS_APPROVED = "审批成功";
    public static final String AUDIT_NOT_APPROVED = "未审批";
    public static final String AUDIT_FAILED = "审批失败";
    public static final String NONE = "-";

    private static final int[] WIDTHS = {
            6, 22, 18, 18, 12, 10, 40,
            12, 12, 70, 14, 38, 40,
            22, 18, 18
    };

    public byte[] write(CheckResponse data) throws IOException {
        FlowType flowType = resolveFlowType(data);
        String label1 = flowType.field1Label;
        String label2 = flowType.field2Label;
        String[] headers = {
                "行号", "身份号码", label1, label2, "最终状态", "审核动作", "审核意见",
                "校验结果", "审批结果", "原因", "申请人", "流程id", "taskId",
                "formType", "流程" + label1, "流程" + label2
        };
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("校验结果");
            CellStyle headerStyle = headerStyle(workbook);
            CellStyle wrapStyle = wrapStyle(workbook);
            CellStyle approvedStyle = statusStyle(workbook, "C6EFCE", "006100");
            CellStyle passedStyle = statusStyle(workbook, "E2EFDA", "375623");
            CellStyle mismatchStyle = statusStyle(workbook, "FFC7CE", "9C0006");
            CellStyle notFoundStyle = statusStyle(workbook, "EDEDED", "595959");

            Row header = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) {
                Cell cell = header.createCell(i);
                cell.setCellValue(headers[i]);
                cell.setCellStyle(headerStyle);
            }

            int rowIndex = 1;
            for (CheckResult result : data.results) {
                Row row = sheet.createRow(rowIndex++);
                String finalStatus = finalStatus(result);
                String auditStatus = auditStatus(result);

                row.createCell(0).setCellValue(result.rowNum);
                row.createCell(1).setCellValue(nullToEmpty(result.idcard));
                row.createCell(2).setCellValue(nullToEmpty(result.field1));
                row.createCell(3).setCellValue(nullToEmpty(result.field2));

                Cell finalCell = row.createCell(4);
                finalCell.setCellValue(finalStatus);
                if (STATUS_APPROVED.equals(finalStatus)) {
                    finalCell.setCellStyle(approvedStyle);
                } else if ("通过".equals(finalStatus)) {
                    finalCell.setCellStyle(passedStyle);
                } else if ("验证不一致".equals(finalStatus)) {
                    finalCell.setCellStyle(mismatchStyle);
                } else {
                    finalCell.setCellStyle(notFoundStyle);
                }

                row.createCell(5).setCellValue(auditActionLabel(result.auditType));
                row.createCell(6).setCellValue(nullToEmpty(result.auditComment));
                row.createCell(7).setCellValue(nullToEmpty(result.statusText));
                row.createCell(8).setCellValue(auditStatus);

                Cell reasonCell = row.createCell(9);
                reasonCell.setCellValue(String.join("；", result.reasons));
                reasonCell.setCellStyle(wrapStyle);

                row.createCell(10).setCellValue(distinct(result, "creator"));
                row.createCell(11).setCellValue(distinct(result, "flowId"));
                row.createCell(12).setCellValue(distinct(result, "taskId"));
                row.createCell(13).setCellValue(firstFlowValue(result, "formType"));
                row.createCell(14).setCellValue(firstFlowValue(result, "formField1"));
                row.createCell(15).setCellValue(firstFlowValue(result, "formField2"));
            }

            for (int i = 0; i < WIDTHS.length; i++) {
                sheet.setColumnWidth(i, WIDTHS[i] * 256);
            }
            sheet.createFreezePane(0, 1);
            sheet.setAutoFilter(new CellRangeAddress(0, Math.max(0, rowIndex - 1), 0, headers.length - 1));

            workbook.write(out);
            return out.toByteArray();
        }
    }

    private FlowType resolveFlowType(CheckResponse data) {
        FlowType flowType = FlowType.fromCode(data.flowType);
        if (flowType == null && data.results != null) {
            for (CheckResult result : data.results) {
                flowType = FlowType.fromCode(result.flowType);
                if (flowType != null) {
                    break;
                }
            }
        }
        return flowType == null ? FlowType.WORK_ATTENDANCE_CARD : flowType;
    }

    public static String finalStatus(CheckResult result) {
        if (STATUS_APPROVED.equals(auditStatus(result))) {
            return STATUS_APPROVED;
        }
        return result.statusText == null ? "" : result.statusText;
    }

    public static String auditStatus(CheckResult result) {
        boolean approved = result.flows != null && result.flows.stream()
                .anyMatch(flow -> Boolean.TRUE.equals(flow.auditSuccess));
        if (approved) {
            return STATUS_APPROVED;
        }
        if (result.auditMessage == null || result.auditMessage.isEmpty()) {
            return NONE;
        }
        if (result.auditMessage.startsWith(AUDIT_NOT_APPROVED)) {
            return AUDIT_NOT_APPROVED;
        }
        return AUDIT_FAILED;
    }

    public static String auditActionLabel(String auditType) {
        if (auditType == null || auditType.isEmpty()) {
            return "同意";
        }
        return "REJECT".equalsIgnoreCase(auditType) ? "拒绝" : "同意";
    }

    private String distinct(CheckResult result, String field) {
        if (result.flows == null) {
            return "";
        }
        Set<String> values = result.flows.stream()
                .map(flow -> {
                    switch (field) {
                        case "creator":
                            return flow.creatorName;
                        case "flowId":
                            return flow.flowId;
                        default:
                            return flow.taskId;
                    }
                })
                .filter(value -> value != null && !value.isEmpty())
                .collect(Collectors.toCollection(LinkedHashSet::new));
        return String.join("；", values);
    }

    private String firstFlowValue(CheckResult result, String field) {
        if (result.flows == null || result.flows.isEmpty()) {
            return "";
        }
        CheckResult.FlowCheck flow = result.flows.get(0);
        switch (field) {
            case "formType":
                return nullToEmpty(flow.formType);
            case "formField1":
                return nullToEmpty(flow.formField1);
            default:
                return nullToEmpty(flow.formField2);
        }
    }

    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private CellStyle headerStyle(XSSFWorkbook workbook) {
        XSSFCellStyle style = workbook.createCellStyle();
        style.setFillForegroundColor(new XSSFColor(new byte[]{(byte) 0x1F, (byte) 0x4E, (byte) 0x78}, null));
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        style.setAlignment(HorizontalAlignment.CENTER);
        style.setVerticalAlignment(VerticalAlignment.CENTER);
        style.setBorderBottom(BorderStyle.THIN);
        XSSFFont font = workbook.createFont();
        font.setBold(true);
        font.setColor(new XSSFColor(new byte[]{(byte) 0xFF, (byte) 0xFF, (byte) 0xFF}, null));
        style.setFont(font);
        return style;
    }

    private CellStyle wrapStyle(XSSFWorkbook workbook) {
        CellStyle style = workbook.createCellStyle();
        style.setWrapText(true);
        style.setVerticalAlignment(VerticalAlignment.TOP);
        return style;
    }

    private CellStyle statusStyle(XSSFWorkbook workbook, String background, String foreground) {
        XSSFCellStyle style = workbook.createCellStyle();
        style.setFillForegroundColor(new XSSFColor(org.apache.poi.util.HexRead.readFromString(background), null));
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        XSSFFont font = workbook.createFont();
        font.setColor(new XSSFColor(org.apache.poi.util.HexRead.readFromString(foreground), null));
        font.setBold(true);
        style.setFont(font);
        return style;
    }
}
