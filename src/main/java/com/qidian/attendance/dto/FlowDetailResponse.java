package com.qidian.attendance.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public class FlowDetailResponse {

    public int Code;
    public String Msg;
    public DetailData Data;
    public String RequestTime;

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class DetailData {
        public ProcessBasic processBasic;
        public Initiator initiator;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class ProcessBasic {
        public String id;
        public String taskId;
        public String taskDefinitionKey;
        public String corpid;
        public String title;
        public String formType;
        public String formJson;
        public String status;
        public Creator creator;
        public Long createTime;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Creator {
        public String userid;
        public String name;
        public String idcard;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Initiator {
        public String userName;
        public String identityNumber;
        public String mobile;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class FormJson {
        public String date;
        public List<String> cardReplacementTimetext;
        public String cardReplacementReason;
        public String idcard;
        public String startTime;
        public String startTimehm;
        public String endTime;
        public String endTimehm;
        public String duration;
        public String reasonForLeave;
    }
}
