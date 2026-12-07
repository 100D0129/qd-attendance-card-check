package com.qidian.attendance.client;

public class FlowApiException extends RuntimeException {

    public FlowApiException(String message) {
        super(message);
    }

    public FlowApiException(String message, Throwable cause) {
        super(message, cause);
    }
}
