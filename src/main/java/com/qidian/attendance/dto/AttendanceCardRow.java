package com.qidian.attendance.dto;

public class AttendanceCardRow {

    public static final String AUDIT_AGREE = "AGREE";
    public static final String AUDIT_REJECT = "REJECT";
    public static final String DEFAULT_AGREE_COMMENT = "同意";

    public int rowNum;
    public String idcard;
    public String flowType;
    public String field1;
    public String field2;
    public String auditType = AUDIT_AGREE;
    public String auditComment = DEFAULT_AGREE_COMMENT;

    public AttendanceCardRow() {
    }

    public AttendanceCardRow(int rowNum, String idcard, String flowType,
                             String field1, String field2,
                             String auditType, String auditComment) {
        this.rowNum = rowNum;
        this.idcard = idcard;
        this.flowType = flowType;
        this.field1 = field1;
        this.field2 = field2;
        this.auditType = auditType;
        this.auditComment = auditComment;
    }
}
