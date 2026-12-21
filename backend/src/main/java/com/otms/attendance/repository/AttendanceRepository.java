package com.otms.attendance.repository;

import com.otms.attendance.model.AttendanceRecord;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface AttendanceRepository extends MongoRepository<AttendanceRecord, String> {
    List<AttendanceRecord> findByDate(String date);
    Optional<AttendanceRecord> findByEmployeeIdAndDate(String employeeId, String date);
    List<AttendanceRecord> findByDateBetweenOrderByDateDesc(String startDate, String endDate);
    List<AttendanceRecord> findByDateBetweenAndEmployeeIdOrderByDateDesc(String startDate, String endDate, String employeeId);
    long deleteByDateLessThan(String beforeDate);
    long countByDateLessThan(String beforeDate);

    // Tenant-scoped queries
    List<AttendanceRecord> findByTenantIdAndDate(String tenantId, String date);
    Optional<AttendanceRecord> findByTenantIdAndEmployeeIdAndDate(String tenantId, String employeeId, String date);
    List<AttendanceRecord> findByTenantIdAndDateBetweenOrderByDateDesc(String tenantId, String startDate, String endDate);
    List<AttendanceRecord> findByTenantIdAndDateBetweenAndEmployeeIdOrderByDateDesc(String tenantId, String startDate, String endDate, String employeeId);
    long deleteByTenantIdAndDateLessThan(String tenantId, String beforeDate);
}
