package com.otms.employeeportal.correction;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface AttendanceCorrectionRepository extends JpaRepository<AttendanceCorrectionRequest, Long> {

    List<AttendanceCorrectionRequest> findByAccountIdOrderByCreatedAtDesc(Long accountId);

    List<AttendanceCorrectionRequest> findByTenantIdOrderByCreatedAtDesc(String tenantId);

    List<AttendanceCorrectionRequest> findByTenantIdAndStatusOrderByCreatedAtDesc(String tenantId, String status);

    Optional<AttendanceCorrectionRequest> findByTenantIdAndEmployeeCodeIgnoreCaseAndAttendanceDate(
            String tenantId, String employeeCode, LocalDate date);

    boolean existsByTenantIdAndEmployeeCodeIgnoreCaseAndAttendanceDateAndStatusIn(
            String tenantId, String employeeCode, LocalDate date, List<String> statuses);

    List<AttendanceCorrectionRequest> findByTenantIdAndAttendanceDateBetweenOrderByCreatedAtDesc(
            String tenantId, LocalDate start, LocalDate end);

    Optional<AttendanceCorrectionRequest> findByIdAndTenantId(Long id, String tenantId);

    Optional<AttendanceCorrectionRequest> findByIdAndAccountId(Long id, Long accountId);
}
