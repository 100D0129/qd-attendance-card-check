package com.qidian.attendance.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public class PendingPageResponse {

    public int Code;
    public String Msg;
    public PendingData Data;
    public String Time;

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class PendingData {
        public List<PendingItem> DataList;
        public int TotalCount;
        public int PageIndex;
        public int PageSize;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class PendingItem {
        public String id;
        public String corpid;
        public String title;
        public String formType;
        public String formTypeCn;
        public String status;
        public String statusCn;
        public String creatorId;
        public String creatorName;
        public String creatorMobile;
        public String creatorIdcard;
        public String createTime;
        public String taskId;
        public String currentNode;
        public String currentAssignee;
    }
}
