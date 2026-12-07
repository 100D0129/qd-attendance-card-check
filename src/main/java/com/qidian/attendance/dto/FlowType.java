package com.qidian.attendance.dto;

public enum FlowType {

    WORK_ATTENDANCE_CARD("work_attendance_card", "补卡", "补卡日期", "补卡时间"),
    ASK_FOR_LEAVE("ask_for_leave", "请假", "请假开始时间", "请假结束时间");

    public final String code;
    public final String name;
    public final String field1Label;
    public final String field2Label;

    FlowType(String code, String name, String field1Label, String field2Label) {
        this.code = code;
        this.name = name;
        this.field1Label = field1Label;
        this.field2Label = field2Label;
    }

    public static FlowType fromCode(String code) {
        String value = code == null ? "" : code.trim();
        for (FlowType type : values()) {
            if (type.code.equalsIgnoreCase(value)) {
                return type;
            }
        }
        return null;
    }
}
