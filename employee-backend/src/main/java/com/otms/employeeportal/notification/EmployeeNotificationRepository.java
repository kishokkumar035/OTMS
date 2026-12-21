package com.otms.employeeportal.notification;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface EmployeeNotificationRepository extends JpaRepository<EmployeeNotification, Long> {
    List<EmployeeNotification> findByAccountIdOrderByCreatedAtDesc(Long accountId);
    Optional<EmployeeNotification> findByIdAndAccountId(Long id, Long accountId);
    long countByAccountIdAndReadFalse(Long accountId);
}
