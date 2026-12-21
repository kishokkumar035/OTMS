package com.otms.employeeportal.notification;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface AdminNotificationRepository extends JpaRepository<AdminNotification, Long> {
    List<AdminNotification> findTop100ByTenantIdOrderByCreatedAtDesc(String tenantId);
    Optional<AdminNotification> findByIdAndTenantId(Long id, String tenantId);
    long countByTenantIdAndReadFalse(String tenantId);
}
