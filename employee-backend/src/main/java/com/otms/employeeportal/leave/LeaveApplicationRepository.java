package com.otms.employeeportal.leave;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface LeaveApplicationRepository extends JpaRepository<LeaveApplication, Long> {
    List<LeaveApplication> findByAccountIdOrderByCreatedAtDesc(Long accountId);
    Optional<LeaveApplication> findByIdAndAccountId(Long id, Long accountId);
    Optional<LeaveApplication> findByIdAndTenantId(Long id, String tenantId);
    List<LeaveApplication> findByTenantIdOrderByCreatedAtDesc(String tenantId);
    List<LeaveApplication> findByTenantIdAndStatusOrderByCreatedAtDesc(String tenantId, String status);
    long countByAccountIdAndStatus(Long accountId, String status);

    @Query("""
            SELECT COUNT(l) > 0 FROM LeaveApplication l
            WHERE l.account.id = :accountId
              AND l.status IN ('PENDING', 'APPROVED')
              AND l.startDate <= :endDate
              AND l.endDate >= :startDate
            """)
    boolean existsOverlappingLeave(
            @Param("accountId") Long accountId,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate);

    @Query("""
            SELECT COUNT(l) > 0 FROM LeaveApplication l
            WHERE l.account.id = :accountId
              AND l.status = :status
              AND l.startDate <= :date
              AND l.endDate >= :date
            """)
    boolean existsByAccountIdAndStatusAndDate(
            @Param("accountId") Long accountId,
            @Param("status") String status,
            @Param("date") LocalDate date);
}
