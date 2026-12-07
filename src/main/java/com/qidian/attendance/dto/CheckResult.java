package com.qidian.attendance.dto;

import java.util.ArrayList;
import java.util.List;

public class CheckResult {

    public static final String STATUS_PASS = "PASS";
    public static final String STATUS_MISMATCH = "MISMATCH";
    public static final String STATUS_NOT_FOUND = "NOT_FOUND";

    public int rowNum;
    public String idcard;
    public String flowType;
    public String field1Label;
    public String field2Label;
    public String field1;
    public String field2;
    public String status;
    public String statusText;
    public String message;
    public String auditMessage;
    public String auditType;
    public String auditComment;
    public List<String> reasons = new ArrayList<>();
    public List<FlowCheck> flows = new ArrayList<>();

    public void applyStatus(String status, String message) {
        this.status = status;
        this.message = message;
        if (STATUS_PASS.equals(status)) {
            this.statusText = "通过";
        } else if (STATUS_MISMATCH.equals(status)) {
            this.statusText = "验证不一致";
        } else {
            this.statusText = "未查询到";
        }
    }

    public static class FlowCheck {
        public String flowId;
        public String taskId;
        public String title;
        public String formType;
        public String creatorName;
        public String creatorIdcard;
        public String formField1;
        public String formField2;

        public boolean idcardMatched;
        public boolean formTypeMatched;
        public boolean field1Matched;
        public boolean field2Matched;
        public boolean passed;

        public Boolean auditSuccess;
        public String auditMessage;

        public List<String> messages = new ArrayList<>();

        public String toSummary() {
            String audit = auditMessage == null ? "" : " 审批=" + auditMessage;
            return String.format(
                    "[%s] 流程id=%s taskId=%s 标题=%s formType=%s 申请人=%s(%s) 时间1=%s 时间2=%s%s %s",
                    passed ? "通过" : "验证不一致", flowId, taskId, title, formType,
                    creatorName, creatorIdcard, formField1, formField2, audit,
                    messages.isEmpty() ? "" : "原因=" + String.join("; ", messages));
        }
    }
}
