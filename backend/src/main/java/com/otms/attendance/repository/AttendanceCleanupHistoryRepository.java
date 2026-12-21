package com.otms.attendance.repository;

import com.otms.attendance.model.AttendanceCleanupHistory;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface AttendanceCleanupHistoryRepository extends MongoRepository<AttendanceCleanupHistory, String> {
    List<AttendanceCleanupHistory> findAllByOrderByCreatedAtDesc(Pageable pageable);
    List<AttendanceCleanupHistory> findByTenantIdOrderByCreatedAtDesc(String tenantId, Pageable pageable);
}
