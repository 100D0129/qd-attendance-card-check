package com.qidian.attendance.dto;

public class CheckProgressResponse {

    public static final String STATUS_QUEUED = "QUEUED";
    public static final String STATUS_RUNNING = "RUNNING";
    public static final String STATUS_DONE = "DONE";
    public static final String STATUS_FAILED = "FAILED";

    public String taskId;
    public String status;
    public int total;
    public int processed;
    public String currentIdcard;
    public long startedAt;
    public long elapsedMillis;
    public long etaMillis;
    public String message;
    public CheckResponse result;
}
