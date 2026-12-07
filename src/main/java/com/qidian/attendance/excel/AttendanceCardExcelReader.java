package com.qidian.attendance.excel;

import com.qidian.attendance.dto.AttendanceCardRow;
import com.qidian.attendance.dto.FlowType;
import com.qidian.attendance.util.DateTimeNormalizer;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

@Component
public class AttendanceCardExcelReader {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DATE_TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    public List<AttendanceCardRow> read(InputStream in, FlowType flowType) throws IOException {
        Workbook workbook;
        try {
            workbook = WorkbookFactory.create(in);
        } catch (IOException e) {
            throw new IllegalArgumentException("无法解析该文件，请确认上传的是有效的 Excel（.xlsx / .xls）");
        }
        try (Workbook wb = workbook) {
            if (wb.getNumberOfSheets() == 0) {
                throw new IllegalArgumentException("Excel 中没有工作表");
            }
            Sheet sheet = wb.getSheetAt(0);
            Header header = locateHeader(sheet, flowType);

            List<AttendanceCardRow> rows = new ArrayList<>();
            List<String> errors = new ArrayList<>();
            for (int r = header.rowIndex + 1; r <= sheet.getLastRowNum(); r++) {
                Row row = sheet.getRow(r);
                if (row == null) {
                    continue;
                }
                String idcard = cellText(row.getCell(header.idcardCol)).replaceAll("\\s", "");
                if (idcard.isEmpty()) {
                    continue;
                }
                int rowNum = r + 1;
                String auditStatusText = cellText(row.getCell(header.auditStatusCol));
                String commentText = cellText(row.getCell(header.commentCol));

                String auditType = null;
                String comment = commentText;
                if (auditStatusText.isEmpty()) {
                    errors.add("第 " + rowNum + " 行：本次审核不能为空，请填写“同意”或“拒绝”");
                } else if (isAgree(auditStatusText)) {
                    auditType = AttendanceCardRow.AUDIT_AGREE;
                    if (comment.isEmpty()) {
                        comment = AttendanceCardRow.DEFAULT_AGREE_COMMENT;
                    }
                } else if (isReject(auditStatusText)) {
                    auditType = AttendanceCardRow.AUDIT_REJECT;
                    if (comment.isEmpty()) {
                        errors.add("第 " + rowNum + " 行：本次审核为“拒绝”时必须填写意见");
                    } else if (!hasMeaningfulText(comment)) {
                        errors.add("第 " + rowNum + " 行：拒绝时的意见需填写有效文字，不能只包含数字或符号");
                    }
                } else {
                    errors.add("第 " + rowNum + " 行：本次审核只能填写“同意”或“拒绝”，当前为“"
                            + auditStatusText + "”");
                }

                String field1 = flowType == FlowType.ASK_FOR_LEAVE
                        ? readLeaveTime(row.getCell(header.field1Col))
                        : readDate(row.getCell(header.field1Col));
                String field2 = flowType == FlowType.ASK_FOR_LEAVE
                        ? readLeaveTime(row.getCell(header.field2Col))
                        : readTime(row.getCell(header.field2Col));

                rows.add(new AttendanceCardRow(
                        rowNum,
                        idcard,
                        flowType.code,
                        field1,
                        field2,
                        auditType == null ? "" : auditType,
                        comment));
            }
            if (!errors.isEmpty()) {
                String detail = errors.size() <= 20
                        ? String.join("；", errors)
                        : String.join("；", errors.subList(0, 20)) + "；……共 " + errors.size() + " 处问题";
                throw new IllegalArgumentException("Excel 本次审核信息有误：" + detail);
            }
            return rows;
        }
    }

    private boolean hasMeaningfulText(String text) {
        return text.codePoints().anyMatch(Character::isLetter);
    }

    private Header locateHeader(Sheet sheet, FlowType flowType) {
        int maxScanRow = Math.min(sheet.getLastRowNum(), 20);
        String firstRowText = "";
        boolean foundIdcard = false;
        boolean foundField1 = false;
        boolean foundField2 = false;
        boolean foundAudit = false;
        boolean foundComment = false;
        for (int r = 0; r <= maxScanRow; r++) {
            Row row = sheet.getRow(r);
            if (row == null) {
                continue;
            }
            Header header = new Header();
            header.rowIndex = r;
            StringBuilder rowText = new StringBuilder();
            for (int c = row.getFirstCellNum(); c < row.getLastCellNum(); c++) {
                String text = normalizeHeader(cellText(row.getCell(c)));
                if (text.isEmpty()) {
                    continue;
                }
                rowText.append(text).append(" | ");
                if (header.idcardCol < 0 && text.contains("身份")) {
                    header.idcardCol = c;
                    foundIdcard = true;
                }
                if (header.field1Col < 0 && matchesField1(text, flowType)) {
                    header.field1Col = c;
                    foundField1 = true;
                }
                if (header.field2Col < 0 && matchesField2(text, flowType)) {
                    header.field2Col = c;
                    foundField2 = true;
                }
                if (header.auditStatusCol < 0 && text.contains("本次审核")) {
                    header.auditStatusCol = c;
                    foundAudit = true;
                }
                if (header.commentCol < 0 && text.contains("意见")) {
                    header.commentCol = c;
                    foundComment = true;
                }
            }
            if (r == 0) {
                firstRowText = rowText.toString();
            }
            if (header.isComplete()) {
                return header;
            }
        }
        List<String> missing = new ArrayList<>();
        if (!foundIdcard) {
            missing.add("身份证号");
        }
        if (!foundField1) {
            missing.add(flowType.field1Label);
        }
        if (!foundField2) {
            missing.add(flowType.field2Label);
        }
        if (!foundAudit) {
            missing.add("本次审核");
        }
        if (!foundComment) {
            missing.add("意见");
        }
        throw new IllegalArgumentException(
                "未找到完整表头，需包含“身份证号”“" + flowType.field1Label + "”“" + flowType.field2Label
                        + "”“本次审核”（同意/拒绝）“意见”五列，缺少：" + String.join("、", missing)
                        + "。首行内容: " + firstRowText);
    }

    private boolean isAgree(String text) {
        return "同意".equals(text) || "AGREE".equalsIgnoreCase(text);
    }

    private boolean isReject(String text) {
        return "拒绝".equals(text) || "REJECT".equalsIgnoreCase(text);
    }

    private boolean matchesField1(String text, FlowType flowType) {
        if (flowType == FlowType.ASK_FOR_LEAVE) {
            return text.contains("开始") && text.contains("时间");
        }
        return text.contains("补卡日期");
    }

    private boolean matchesField2(String text, FlowType flowType) {
        if (flowType == FlowType.ASK_FOR_LEAVE) {
            return text.contains("结束") && text.contains("时间");
        }
        return text.contains("补卡时间");
    }

    private String normalizeHeader(String text) {
        return text.replace('\u00A0', ' ')
                .replaceAll("\\s", "")
                .replace("*", "")
                .trim();
    }

    private String readDate(Cell cell) {
        if (cell == null) {
            return "";
        }
        if (cell.getCellType() == CellType.NUMERIC) {
            LocalDate date = numericToDate(cell);
            if (date != null) {
                return date.toString();
            }
        }
        return DateTimeNormalizer.normalizeDate(cellText(cell));
    }

    private String readTime(Cell cell) {
        if (cell == null) {
            return "";
        }
        if (cell.getCellType() == CellType.NUMERIC) {
            double value = cell.getNumericCellValue();
            if (value >= 0 && value < 1) {
                long seconds = Math.round(value * 24 * 3600);
                return String.format("%02d:%02d", seconds / 3600, seconds % 3600 / 60);
            }
            if (DateUtil.isCellDateFormatted(cell)) {
                LocalTime time = cell.getLocalDateTimeCellValue().toLocalTime();
                return String.format("%02d:%02d", time.getHour(), time.getMinute());
            }
        }
        return DateTimeNormalizer.normalizeTime(cellText(cell));
    }

    private String readLeaveTime(Cell cell) {
        if (cell == null) {
            return "";
        }
        if (cell.getCellType() == CellType.NUMERIC) {
            double value = cell.getNumericCellValue();
            if (DateUtil.isCellDateFormatted(cell) || value > 20000) {
                return cell.getLocalDateTimeCellValue().format(DATE_TIME_FMT);
            }
        }
        return DateTimeNormalizer.normalizeLeaveTime(cellText(cell), null);
    }

    private LocalDate numericToDate(Cell cell) {
        double value = cell.getNumericCellValue();
        if (DateUtil.isCellDateFormatted(cell) || value > 20000) {
            return cell.getLocalDateTimeCellValue().toLocalDate();
        }
        return null;
    }

    private String cellText(Cell cell) {
        if (cell == null) {
            return "";
        }
        switch (cell.getCellType()) {
            case STRING:
                return cell.getStringCellValue().trim();
            case NUMERIC:
                if (DateUtil.isCellDateFormatted(cell)) {
                    LocalDateTime dt = cell.getLocalDateTimeCellValue();
                    if (dt.toLocalTime().equals(LocalTime.MIDNIGHT)) {
                        return dt.toLocalDate().toString();
                    }
                    return dt.toLocalDate() + " " + dt.toLocalTime().format(TIME_FMT);
                }
                return BigDecimal.valueOf(cell.getNumericCellValue()).stripTrailingZeros().toPlainString();
            case BOOLEAN:
                return String.valueOf(cell.getBooleanCellValue());
            case FORMULA:
                CellType cachedType = cell.getCachedFormulaResultType();
                if (cachedType == CellType.STRING) {
                    return cell.getStringCellValue().trim();
                }
                if (cachedType == CellType.NUMERIC) {
                    return new DataFormatter().formatCellValue(cell).trim();
                }
                return "";
            default:
                return "";
        }
    }

    private static class Header {
        int rowIndex;
        int idcardCol = -1;
        int field1Col = -1;
        int field2Col = -1;
        int auditStatusCol = -1;
        int commentCol = -1;

        boolean isComplete() {
            return idcardCol >= 0 && field1Col >= 0 && field2Col >= 0
                    && auditStatusCol >= 0 && commentCol >= 0;
        }
    }
}
