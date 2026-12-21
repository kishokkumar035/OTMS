package com.otms.employeeportal.audit;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface AttendanceAuditLogRepository extends JpaRepository<AttendanceAuditLog, Long> {
    List<AttendanceAuditLog> findTop100ByTenantIdOrderByCreatedAtDesc(String tenantId);
    List<AttendanceAuditLog> findByTenantIdAndSubjectIdIgnoreCaseOrderByCreatedAtDesc(String tenantId, String subjectId);
}
