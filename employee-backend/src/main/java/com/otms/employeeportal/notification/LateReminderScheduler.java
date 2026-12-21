package com.otms.employeeportal.notification;

import com.otms.employeeportal.attendance.PortalAttendanceRepository;
import com.otms.employeeportal.authentication.EmployeeAccount;
import com.otms.employeeportal.authentication.EmployeeAccountRepository;
import com.otms.employeeportal.database.OtmsExistingDbService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Component
public class LateReminderScheduler {

    private static final Logger log = LoggerFactory.getLogger(LateReminderScheduler.class);
    private final EmployeeAccountRepository accountRepository;
    private final PortalAttendanceRepository attendanceRepository;
    private final OtmsExistingDbService existingDbService;
    private final NotificationService notificationService;

    public LateReminderScheduler(
            EmployeeAccountRepository accountRepository,
            PortalAttendanceRepository attendanceRepository,
            OtmsExistingDbService existingDbService,
            NotificationService notificationService) {
        this.accountRepository = accountRepository;
        this.attendanceRepository = attendanceRepository;
        this.existingDbService = existingDbService;
        this.notificationService = notificationService;
    }

    @Scheduled(cron = "0 30 10 * * MON-SAT")
    public void sendLateReminders() {
        LocalDate today = LocalDate.now();
        String todayStr = today.toString();
        String timeStr = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"));

        Map<String, List<EmployeeAccount>> byTenant = accountRepository.findAll().stream()
                .filter(a -> "ACTIVE".equalsIgnoreCase(a.getAccountStatus()))
                .collect(Collectors.groupingBy(EmployeeAccount::getTenantId));

        for (var entry : byTenant.entrySet()) {
            String tenantId = entry.getKey();
            int lateCount = 0;
            StringBuilder adminMsg = new StringBuilder();

            for (EmployeeAccount account : entry.getValue()) {
                boolean checkedIn = attendanceRepository
                        .findByTenantIdAndSubjectTypeAndSubjectIdIgnoreCaseAndAttendanceDate(
                                tenantId, "EMPLOYEE", account.getEmployeeCode(), today)
                        .map(r -> r.getCheckInTime() != null)
                        .orElse(false);

                if (!checkedIn) {
                    lateCount++;
                    notificationService.notifyEmployee(
                            account.getId(),
                            "Check-In Reminder",
                            "You have not checked in yet today (" + todayStr + "). Please mark your attendance via the OTMS Employee Portal.",
                            "ATTENDANCE"
                    );
                    String name = existingDbService.findByExternalId(account.getExternalEmployeeId())
                            .map(e -> e.name() + " (" + account.getEmployeeCode() + ")")
                            .orElse(account.getEmployeeCode());
                    adminMsg.append("• ").append(name).append("\n");
                }
            }

            if (lateCount > 0) {
                notificationService.notifyAdmin(
                        tenantId,
                        lateCount + " Employee(s) Not Checked In",
                        lateCount + " employee(s) have not checked in as of " + timeStr + " today (" + todayStr + "):\n" + adminMsg,
                        "LATE_CHECKIN",
                        null
                );
            }
        }
        log.info("LateReminderScheduler run completed at {}", timeStr);
    }
}
