package com.otms.employeeportal.correction;

import java.time.Instant;
import java.time.LocalDate;

public record CorrectionRequestDto(
        Long id,
        String tenantId,
        String employeeCode,
        String externalEmployeeId,
        LocalDate attendanceDate,
        String reason,
        String requestedCheckIn,
        String requestedCheckOut,
        boolean hasDocument,
        String documentName,
        String currentStatus,
        Instant currentCheckIn,
        Instant currentCheckOut,
        String status,
        String adminRemarks,
        String reviewedByAdminId,
        Instant reviewedAt,
        Instant approvedCheckIn,
        Instant approvedCheckOut,
        String approvedStatus,
        Instant createdAt,
        Instant updatedAt
) {}
