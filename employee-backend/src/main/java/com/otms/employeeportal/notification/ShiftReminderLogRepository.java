package com.otms.employeeportal.notification;

import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDate;
import java.util.List;

public interface ShiftReminderLogRepository extends JpaRepository<ShiftReminderLog, Long> {
    boolean existsByTenantIdAndAccountIdAndShiftIdAndShiftDateAndReminderTypeAndScheduledTimeAndChannel(
            String tenantId, Long accountId, Long shiftId, LocalDate shiftDate, String reminderType, String scheduledTime, String channel);

    List<ShiftReminderLog> findTop100ByTenantIdOrderBySentAtDesc(String tenantId);
}
