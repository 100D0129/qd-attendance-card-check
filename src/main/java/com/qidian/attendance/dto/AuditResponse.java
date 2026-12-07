package com.qidian.attendance.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public class AuditResponse {

    public int Code;
    public String Msg;
}
