package com.qidian.attendance.dto;

import java.util.ArrayList;
import java.util.List;

public class CheckResponse {

    public String fileName;
    public String flowType;
    public String checkedAt;
    public int totalRows;
    public int passedRows;
    public int mismatchRows;
    public int notFoundRows;
    public int auditSuccessCount;
    public List<CheckResult> results = new ArrayList<>();
}
