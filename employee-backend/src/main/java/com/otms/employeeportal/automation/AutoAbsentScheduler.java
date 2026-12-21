package com.otms.employeeportal.automation;

import com.otms.employeeportal.attendance.PortalAttendanceRecord;
import com.otms.employeeportal.attendance.PortalAttendanceRepository;
import com.otms.employeeportal.authentication.EmployeeAccount;
import com.otms.employeeportal.authentication.EmployeeAccountRepository;
import com.otms.employeeportal.leave.LeaveApplicationRepository;
import com.otms.employeeportal.notification.NotificationService;
import com.otms.employeeportal.shift.CompanyShiftConfig;
import com.otms.employeeportal.shift.ShiftService;
import com.otms.employeeportal.shift.WorkShift;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.*;
import java.util.List;
import java.util.Optional;

@Component
public class AutoAbsentScheduler {

    private static final Logger log = LoggerFactory.getLogger(AutoAbsentScheduler.class);

    private final EmployeeAccountRepository accountRepository;
    private final PortalAttendanceRepository attendanceRepository;
    private final ShiftService shiftService;
    private final LeaveApplicationRepository leaveApplicationRepository;
    private final NotificationService notificationService;
    private final AbsentJobRunRepository absentJobRunRepository;

    public AutoAbsentScheduler(
            EmployeeAccountRepository accountRepository,
            PortalAttendanceRepository attendanceRepository,
            ShiftService shiftService,
            LeaveApplicationRepository leaveApplicationRepository,
            NotificationService notificationService,
            AbsentJobRunRepository absentJobRunRepository) {
        this.accountRepository = accountRepository;
        this.attendanceRepository = attendanceRepository;
        this.shiftService = shiftService;
        this.leaveApplicationRepository = leaveApplicationRepository;
        this.notificationService = notificationService;
        this.absentJobRunRepository = absentJobRunRepository;
    }

    @Scheduled(fixedRate = 30 * 60 * 1000L, initialDelay = 60 * 1000L)
    public void runAbsentDetection() {
        List<String> tenantIds = accountRepository.findAllDistinctTenantIds();

        for (String tenantId : tenantIds) {
            try {
                processAbsentForTenant(tenantId);
            } catch (Exception e) {
                log.error("AutoAbsentScheduler error for tenant {}: {}", tenantId, e.getMessage(), e);
            }
        }
    }

    private void processAbsentForTenant(String tenantId) {
        CompanyShiftConfig cfg = shiftService.getOrCreateConfig(tenantId);
        ZoneId zone = shiftService.resolveZoneId(tenantId);
        LocalDate today = LocalDate.now(zone);
        ZonedDateTime nowZdt = ZonedDateTime.now(zone);

        if (!shiftService.isWorkingDay(cfg, today)) {
            log.debug("AutoAbsent: {} - {} is not a working day, skipping.", tenantId, today);
            return;
        }

        if (absentJobRunRepository.existsByTenantIdAndRunDate(tenantId, today)) {
            log.debug("AutoAbsent: {} - already ran for {}, skipping.", tenantId, today);
            return;
        }

        List<EmployeeAccount> activeAccounts = accountRepository.findByTenantIdAndAccountStatus(tenantId, "ACTIVE");
        int absentCount = 0;

        for (EmployeeAccount account : activeAccounts) {
            try {
                if (shouldMarkAbsent(tenantId, account, cfg, zone, today, nowZdt)) {
                    markAbsent(tenantId, account, today);
                    absentCount++;
                }
            } catch (Exception e) {
                // Unique constraint violation or other expected errors
                log.debug("AutoAbsent: skip {} on {}: {}", account.getEmployeeCode(), today, e.getMessage());
            }
        }

        AbsentJobRun run = new AbsentJobRun();
        run.setTenantId(tenantId);
        run.setRunDate(today);
        run.setEmployeesProcessed(activeAccounts.size());
        run.setAbsentMarked(absentCount);
        run.setProcessedAt(Instant.now());

        try {
            absentJobRunRepository.save(run);
        } catch (Exception e) {
            // Another node saved the run record concurrently — not a problem
            log.debug("AutoAbsent: job run record already exists for {} on {}", tenantId, today);
        }

        log.info("AutoAbsent: tenant={} date={} processed={} absent={}",
                tenantId, today, activeAccounts.size(), absentCount);
    }

    private boolean shouldMarkAbsent(
            String tenantId,
            EmployeeAccount account,
            CompanyShiftConfig cfg,
            ZoneId zone,
            LocalDate today,
            ZonedDateTime nowZdt) {

        Optional<WorkShift> shiftOpt = shiftService.resolveAssignedShift(tenantId, account.getEmployeeCode());

        LocalTime endTime = shiftOpt.map(WorkShift::getEndTime).orElse(LocalTime.of(18, 30));
        int grace = shiftOpt.map(WorkShift::getGraceMinutes).orElse(cfg.getLateGraceMinutes());
        boolean overnight = shiftOpt.map(WorkShift::isOvernight).orElse(false);

        ZonedDateTime deadline;
        if (overnight) {
            deadline = ZonedDateTime.of(today.plusDays(1), endTime, zone).plusMinutes(grace);
        } else {
            deadline = ZonedDateTime.of(today, endTime, zone).plusMinutes(grace);
        }

        if (nowZdt.isBefore(deadline)) {
            return false; // Shift deadline not yet passed
        }

        Optional<PortalAttendanceRecord> existing = attendanceRepository
                .findByTenantIdAndSubjectTypeAndSubjectIdIgnoreCaseAndAttendanceDate(
                        tenantId, "EMPLOYEE", account.getEmployeeCode(), today);

        if (existing.isPresent()) {
            return false; // Already has an attendance record for today
        }

        boolean onLeave = leaveApplicationRepository.existsByAccountIdAndStatusAndDate(
                account.getId(), "APPROVED", today);
        if (onLeave) {
            return false; // On approved leave
        }

        return true;
    }

    private void markAbsent(String tenantId, EmployeeAccount account, LocalDate today) {
        Instant now = Instant.now();
        PortalAttendanceRecord absent = new PortalAttendanceRecord();
        absent.setTenantId(tenantId);
        absent.setSubjectType("EMPLOYEE");
        absent.setSubjectId(account.getEmployeeCode());
        absent.setExternalEmployeeId(account.getExternalEmployeeId());
        absent.setAttendanceDate(today);
        absent.setStatus("absent");
        absent.setSource("AUTO_ABSENT");
        absent.setVerificationStatus("AUTO_ABSENT");
        absent.setGpsVerified(false);
        absent.setCreatedAt(now);
        absent.setUpdatedAt(now);
        attendanceRepository.save(absent);

        notificationService.notifyEmployee(
                account.getId(),
                "Attendance Not Marked",
                "You have been automatically marked Absent for " + today +
                        " as no check-in was recorded after shift hours. Submit a correction request if you were present.",
                "ABSENT"
        );

        log.info("AutoAbsent: marked absent - tenant={} employee={} date={}",
                tenantId, account.getEmployeeCode(), today);
    }
}
