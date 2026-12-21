package com.otms.employeeportal.correction;

public record ReviewRequestBody(
        String decision,
        String remarks,
        String approvedCheckIn,
        String approvedCheckOut
) {}
