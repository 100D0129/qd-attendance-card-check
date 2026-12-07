package com.qidian.attendance.excel;

import com.qidian.attendance.dto.AttendanceCardRow;
import com.qidian.attendance.dto.FlowType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AttendanceCardExcelReaderTest {

    private static final String IDCARD = "410928198611160088";
    private final AttendanceCardExcelReader reader = new AttendanceCardExcelReader();

    @Test
    void rejectsWhenAuditColumnsMissing() {
        byte[] xlsx = workbook(
                new String[]{"身份号码", "补卡日期", "补卡时间"},
                new String[][]{{IDCARD, "2026-10-01", "09:30"}});

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> reader.read(new ByteArrayInputStream(xlsx), FlowType.WORK_ATTENDANCE_CARD));

        assertTrue(e.getMessage().contains("本次审核"));
        assertTrue(e.getMessage().contains("意见"));
    }

    @Test
    void fillsAgreeCommentWhenAgreeWithoutComment() throws Exception {
        byte[] xlsx = workbook(
                new String[]{"身份号码", "补卡日期", "补卡时间", "本次审核", "意见"},
                new String[][]{
                        {IDCARD, "2026-10-01", "09:30", "同意", ""},
                        {IDCARD, "2026-10-02", "10:00", "同意", ""}
                });

        List<AttendanceCardRow> rows = reader.read(new ByteArrayInputStream(xlsx), FlowType.WORK_ATTENDANCE_CARD);

        assertEquals(AttendanceCardRow.AUDIT_AGREE, rows.get(0).auditType);
        assertEquals("同意", rows.get(0).auditComment);
        assertEquals(AttendanceCardRow.AUDIT_AGREE, rows.get(1).auditType);
        assertEquals("同意", rows.get(1).auditComment);
    }

    @Test
    void rejectsBlankReviewStatus() {
        byte[] xlsx = workbook(
                new String[]{"身份号码", "补卡日期", "补卡时间", "本次审核", "意见"},
                new String[][]{{IDCARD, "2026-10-01", "09:30", "", ""}});

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> reader.read(new ByteArrayInputStream(xlsx), FlowType.WORK_ATTENDANCE_CARD));

        assertTrue(e.getMessage().contains("第 2 行"));
        assertTrue(e.getMessage().contains("本次审核不能为空"));
    }

    @Test
    void parsesRejectWithComment() throws Exception {
        byte[] xlsx = workbook(
                new String[]{"身份号码", "补卡日期", "补卡时间", "本次审核", "意见"},
                new String[][]{{IDCARD, "2026-10-01", "09:30", "拒绝", "补卡时间与打卡记录不符"}});

        List<AttendanceCardRow> rows = reader.read(new ByteArrayInputStream(xlsx), FlowType.WORK_ATTENDANCE_CARD);

        assertEquals(AttendanceCardRow.AUDIT_REJECT, rows.get(0).auditType);
        assertEquals("补卡时间与打卡记录不符", rows.get(0).auditComment);
    }

    @Test
    void rejectsBlankRejectComment() {
        byte[] xlsx = workbook(
                new String[]{"身份号码", "补卡日期", "补卡时间", "本次审核", "意见"},
                new String[][]{{IDCARD, "2026-10-01", "09:30", "拒绝", "   "}});

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> reader.read(new ByteArrayInputStream(xlsx), FlowType.WORK_ATTENDANCE_CARD));

        assertTrue(e.getMessage().contains("第 2 行"));
        assertTrue(e.getMessage().contains("必须填写意见"));
    }

    @Test
    void rejectsMeaninglessRejectComment() {
        byte[] xlsx = workbook(
                new String[]{"身份号码", "补卡日期", "补卡时间", "本次审核", "意见"},
                new String[][]{
                        {IDCARD, "2026-10-01", "09:30", "拒绝", "123456"},
                        {IDCARD, "2026-10-02", "09:30", "拒绝", "！！！"}
                });

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> reader.read(new ByteArrayInputStream(xlsx), FlowType.WORK_ATTENDANCE_CARD));

        assertTrue(e.getMessage().contains("第 2 行"));
        assertTrue(e.getMessage().contains("第 3 行"));
        assertTrue(e.getMessage().contains("有效文字"));
    }

    @Test
    void rejectsUnknownAuditStatus() {
        byte[] xlsx = workbook(
                new String[]{"身份号码", "补卡日期", "补卡时间", "本次审核", "意见"},
                new String[][]{{IDCARD, "2026-10-01", "09:30", "待定", ""}});

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> reader.read(new ByteArrayInputStream(xlsx), FlowType.WORK_ATTENDANCE_CARD));

        assertTrue(e.getMessage().contains("第 2 行"));
        assertTrue(e.getMessage().contains("只能填写"));
    }

    @Test
    void rejectsWhenCommentColumnMissing() {
        byte[] xlsx = workbook(
                new String[]{"身份号码", "补卡日期", "补卡时间", "本次审核"},
                new String[][]{{IDCARD, "2026-10-01", "09:30", "同意"}});

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> reader.read(new ByteArrayInputStream(xlsx), FlowType.WORK_ATTENDANCE_CARD));

        assertTrue(e.getMessage().contains("缺少"));
        assertTrue(e.getMessage().contains("意见"));
    }

    @Test
    void readsLeaveStartAndEndTime() throws Exception {
        byte[] xlsx = workbook(
                new String[]{"身份号码", "请假开始时间", "请假结束时间", "本次审核", "意见"},
                new String[][]{{IDCARD, "2026-11-01 09:36", "2026-11-07 18:06", "同意", ""}});

        List<AttendanceCardRow> rows = reader.read(new ByteArrayInputStream(xlsx), FlowType.ASK_FOR_LEAVE);

        assertEquals(1, rows.size());
        assertEquals("2026-11-01 09:36", rows.get(0).field1);
        assertEquals("2026-11-07 18:06", rows.get(0).field2);
        assertEquals(AttendanceCardRow.AUDIT_AGREE, rows.get(0).auditType);
        assertEquals("同意", rows.get(0).auditComment);
    }

    @Test
    void normalizesLeaveHalfDayMarkerToChinese() throws Exception {
        byte[] xlsx = workbook(
                new String[]{"身份号码", "请假开始时间", "请假结束时间", "本次审核", "意见"},
                new String[][]{
                        {IDCARD, "2026-11-01 上午", "2026-11-07 下午", "同意", ""},
                        {IDCARD, "2026-11-08 AM", "2026-11-09 PM", "同意", ""}
                });

        List<AttendanceCardRow> rows = reader.read(new ByteArrayInputStream(xlsx), FlowType.ASK_FOR_LEAVE);

        assertEquals("2026-11-01 上午", rows.get(0).field1);
        assertEquals("2026-11-07 下午", rows.get(0).field2);
        assertEquals("2026-11-08 上午", rows.get(1).field1);
        assertEquals("2026-11-09 下午", rows.get(1).field2);
    }

    @Test
    void rejectsLeaveSheetMissingHeader() {
        byte[] xlsx = workbook(
                new String[]{"身份号码", "补卡日期", "补卡时间"},
                new String[][]{{IDCARD, "2026-10-01", "09:30"}});

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> reader.read(new ByteArrayInputStream(xlsx), FlowType.ASK_FOR_LEAVE));

        assertTrue(e.getMessage().contains("请假开始时间"));
        assertTrue(e.getMessage().contains("请假结束时间"));
    }

    @Test
    void rejectsWorkflowExportMissingReviewColumns() {
        byte[] xlsx = workbook(
                new String[]{"申请人姓名", "身份证号", "请假开始时间", "请假结束时间", "审批状态"},
                new String[][]{{"张三", IDCARD, "2026-11-01 09:36", "2026-11-07 18:06", "审批中"}});

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> reader.read(new ByteArrayInputStream(xlsx), FlowType.ASK_FOR_LEAVE));

        assertTrue(e.getMessage().contains("缺少"));
        assertTrue(e.getMessage().contains("本次审核"));
        assertTrue(e.getMessage().contains("意见"));
    }

    @Test
    void readsReviewStatusAlongsideWorkflowApprovalStatus() throws Exception {
        byte[] xlsx = workbook(
                new String[]{"身份证号", "请假开始时间", "请假结束时间", "审批状态", "本次审核", "意见"},
                new String[][]{{IDCARD, "2026-11-01 09:36", "2026-11-07 18:06", "审批中", "拒绝", "请假时间与排班不符"}});

        List<AttendanceCardRow> rows = reader.read(new ByteArrayInputStream(xlsx), FlowType.ASK_FOR_LEAVE);

        assertEquals(AttendanceCardRow.AUDIT_REJECT, rows.get(0).auditType);
        assertEquals("请假时间与排班不符", rows.get(0).auditComment);
    }

    private byte[] workbook(String[] header, String[][] rows) {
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
