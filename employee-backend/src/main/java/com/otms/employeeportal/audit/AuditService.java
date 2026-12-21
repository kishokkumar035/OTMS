package com.otms.employeeportal.audit;

import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;

@Service
public class AuditService {

    private final AttendanceAuditLogRepository auditLogRepository;

    public AuditService(AttendanceAuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    public void log(
            String tenantId,
            Long attendanceRecordId,
            String subjectType,
            String subjectId,
            LocalDate attendanceDate,
            String actionType,
            String previousStatus,
            String newStatus,
            Instant previousCheckIn,
            Instant newCheckIn,
            Instant previousCheckOut,
            Instant newCheckOut,
            String reason,
            String actorId,
            String actorRole,
            Double lat,
            Double lng,
            Double accuracyM,
            Double distanceM,
            String ipAddress
    ) {
        AttendanceAuditLog entry = new AttendanceAuditLog();
        entry.setTenantId(tenantId != null && !tenantId.isBlank() ? tenantId : "TNT-DEFAULT");
        entry.setAttendanceRecordId(attendanceRecordId);
        entry.setSubjectType(subjectType);
        entry.setSubjectId(subjectId);
        entry.setAttendanceDate(attendanceDate);
        entry.setActionType(actionType);
        entry.setPreviousStatus(previousStatus);
        entry.setNewStatus(newStatus);
        entry.setPreviousCheckIn(previousCheckIn);
        entry.setNewCheckIn(newCheckIn);
        entry.setPreviousCheckOut(previousCheckOut);
        entry.setNewCheckOut(newCheckOut);
        entry.setReason(reason);
        entry.setActorId(actorId);
        entry.setActorRole(actorRole);
        entry.setLatitude(lat);
        entry.setLongitude(lng);
        entry.setAccuracyM(accuracyM);
        entry.setDistanceM(distanceM);
        entry.setIpAddress(ipAddress);
        entry.setCreatedAt(Instant.now());
        auditLogRepository.save(entry);
    }
}
