package com.otms.employeeportal.attendance;

import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface PortalAttendanceRepository extends JpaRepository<PortalAttendanceRecord, Long> {
    Optional<PortalAttendanceRecord> findByTenantIdAndSubjectTypeAndSubjectIdIgnoreCaseAndAttendanceDate(
            String tenantId, String subjectType, String subjectId, LocalDate attendanceDate);

    List<PortalAttendanceRecord> findByTenantIdAndSubjectTypeAndSubjectIdIgnoreCaseOrderByAttendanceDateDesc(
            String tenantId, String subjectType, String subjectId);

    List<PortalAttendanceRecord> findByTenantIdAndSubjectTypeAndSubjectIdIgnoreCaseAndAttendanceDateBetweenOrderByAttendanceDateDesc(
            String tenantId, String subjectType, String subjectId, LocalDate startDate, LocalDate endDate);

    List<PortalAttendanceRecord> findByTenantIdAndSubjectTypeAndAttendanceDateBetweenOrderByAttendanceDateDescUpdatedAtDesc(
            String tenantId, String subjectType, LocalDate startDate, LocalDate endDate);

    List<PortalAttendanceRecord> findByTenantIdAndSubjectTypeAndAttendanceDateOrderByUpdatedAtDesc(
            String tenantId, String subjectType, LocalDate date);
}
