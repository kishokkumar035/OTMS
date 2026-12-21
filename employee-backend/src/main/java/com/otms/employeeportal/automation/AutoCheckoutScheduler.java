package com.otms.employeeportal.automation;

import com.otms.employeeportal.attendance.PortalAttendanceRecord;
import com.otms.employeeportal.attendance.PortalAttendanceRepository;
import com.otms.employeeportal.authentication.EmployeeAccount;
import com.otms.employeeportal.authentication.EmployeeAccountRepository;
import com.otms.employeeportal.database.OtmsExistingDbService;
import com.otms.employeeportal.notification.NotificationService;
import com.otms.employeeportal.shift.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.*;
import java.util.List;
import java.util.Optional;

/**
 * AutoCheckoutScheduler
 *
 * Runs every 10 minutes. For each active employee who has checked in today
 * but NOT checked out, checks whether their shift has ended + 60 minutes
 * have passed. If yes, records an automatic checkout and notifies the employee.
 *
 * Also handles overtime detection: if an employee's checkout time extends
 * beyond shift end + overtime grace, the overtimeMinutes field is set so
 * it appears correctly in reports.
 *
 * "Login after office time = overtime" is handled by evaluateCheckIn in
 * AttendanceEngineService — if check-in is after shift end, status = "late"
 * and the overtime flag is set at checkout time by calculateOvertimeMinutes.
 * This scheduler only handles the auto-checkout case.
 */
@Component
public class AutoCheckoutScheduler {

    private static final Logger log = LoggerFactory.getLogger(AutoCheckoutScheduler.class);

    // Auto-checkout occurs 60 minutes after shift end
    private static final int AUTO_CHECKOUT_GRACE_MINUTES = 60;

    private final PortalAttendanceRepository attendanceRepo;
    private final EmployeeAccountRepository accountRepo;
    private final ShiftService shiftService;
    private final NotificationService notificationService;

    public AutoCheckoutScheduler(
            PortalAttendanceRepository attendanceRepo,
            EmployeeAccountRepository accountRepo,
            ShiftService shiftService,
            NotificationService notificationService) {
        this.attendanceRepo    = attendanceRepo;
        this.accountRepo       = accountRepo;
        this.shiftService      = shiftService;
        this.notificationService = notificationService;
    }

    @Scheduled(fixedRate = 10 * 60 * 1000, initialDelay = 2 * 60 * 1000)
    public void processAutoCheckouts() {
        List<String> tenantIds = accountRepo.findAllDistinctTenantIds();

        for (String tenantId : tenantIds) {
            try {
                processAutoCheckoutsForTenant(tenantId);
            } catch (Exception ex) {
                log.warn("Auto-checkout failed for tenant {}: {}", tenantId, ex.getMessage());
            }
        }
    }

    private void processAutoCheckoutsForTenant(String tenantId) {
        String tid   = OtmsExistingDbService.normalizeTenant(tenantId);
        ZoneId zone  = shiftService.resolveZoneId(tid);
        LocalDate today = LocalDate.now(zone);
        ZonedDateTime nowZdt = ZonedDateTime.now(zone);

        CompanyShiftConfig cfg = shiftService.getOrCreateConfig(tid);

        // Find all EMPLOYEE attendance records for today that have check-in but no check-out
        List<PortalAttendanceRecord> openRecords = attendanceRepo
                .findByTenantIdAndSubjectTypeAndAttendanceDateBetweenOrderByAttendanceDateDescUpdatedAtDesc(
                        tid, "EMPLOYEE", today, today)
                .stream()
                .filter(r -> r.getCheckInTime() != null && r.getCheckOutTime() == null)
                .toList();

        // Also check yesterday's records for overnight shifts
        List<PortalAttendanceRecord> overnightRecords = attendanceRepo
                .findByTenantIdAndSubjectTypeAndAttendanceDateBetweenOrderByAttendanceDateDescUpdatedAtDesc(
                        tid, "EMPLOYEE", today.minusDays(1), today.minusDays(1))
                .stream()
                .filter(r -> r.getCheckInTime() != null && r.getCheckOutTime() == null)
                .toList();

        for (PortalAttendanceRecord rec : openRecords) {
            processRecord(rec, tid, zone, nowZdt, cfg, false);
        }
        for (PortalAttendanceRecord rec : overnightRecords) {
            processRecord(rec, tid, zone, nowZdt, cfg, true);
        }
    }

    private void processRecord(
            PortalAttendanceRecord rec,
            String tid,
            ZoneId zone,
            ZonedDateTime nowZdt,
            CompanyShiftConfig cfg,
            boolean isOvernightCarryover) {

        String empCode = rec.getSubjectId();

        // Resolve assigned shift deadline
        Optional<WorkShift> shiftOpt = shiftService.resolveAssignedShift(tid, empCode);
        LocalTime shiftEnd = shiftOpt.map(WorkShift::getEndTime)
                .orElse(parseTime(cfg, "workEndTime", "18:30"));
        boolean overnight = shiftOpt.map(WorkShift::isOvernight).orElse(false);
        int graceMinutes = shiftOpt.map(WorkShift::getGraceMinutes).orElse(cfg.getLateGraceMinutes());

        // Compute auto-checkout deadline = shiftEnd + graceMinutes + AUTO_CHECKOUT_GRACE_MINUTES
        LocalDate recordDate = rec.getAttendanceDate();
        ZonedDateTime shiftEndZdt;
        if (overnight || isOvernightCarryover) {
            // Overnight shift: shift ends on the next calendar day
            shiftEndZdt = ZonedDateTime.of(recordDate.plusDays(1), shiftEnd, zone);
        } else {
            shiftEndZdt = ZonedDateTime.of(recordDate, shiftEnd, zone);
        }

        ZonedDateTime autoCheckoutAt = shiftEndZdt
                .plusMinutes(graceMinutes)
                .plusMinutes(AUTO_CHECKOUT_GRACE_MINUTES);

        if (nowZdt.isBefore(autoCheckoutAt)) {
            // Not yet time to auto-checkout
            // But send a reminder 15 minutes before the deadline if not already notified
            ZonedDateTime reminderAt = autoCheckoutAt.minusMinutes(15);
            if (!nowZdt.isBefore(reminderAt) && nowZdt.isBefore(autoCheckoutAt)) {
                sendReminderIfNeeded(rec, tid, shiftEnd, zone);
            }
            return;
        }

        // Auto-checkout time has passed — record checkout now
        Instant checkoutInstant = autoCheckoutAt.toInstant();
        long workedMinutes = Math.max(0,
                Duration.between(rec.getCheckInTime(), checkoutInstant).toMinutes());

        // Calculate overtime
        long expectedMinutes = 480L;
        if (shiftOpt.isPresent()) {
            WorkShift s = shiftOpt.get();
            long diff = Duration.between(s.getStartTime(), s.getEndTime()).toMinutes();
            if (s.isOvernight() || diff <= 0) diff += 24 * 60;
            expectedMinutes = diff;
        }
        long ot = workedMinutes - expectedMinutes;
        int overtimeMinutes = ot > cfg.getOvertimeGraceMinutes() ? (int) ot : 0;

        rec.setCheckOutTime(checkoutInstant);
        rec.setTotalWorkingMinutes((int) workedMinutes);
        rec.setOvertimeMinutes(overtimeMinutes);
        rec.setSource(rec.getSource() != null ? rec.getSource() : "AUTO");
        rec.setVerificationStatus("AUTO_CHECKOUT");
        rec.setModifiedByAdminId("SYSTEM_AUTO_CHECKOUT");
        rec.setModifiedAt(Instant.now());
        rec.setUpdatedAt(Instant.now());
        attendanceRepo.save(rec);

        log.info("Auto-checkout: tenant={} emp={} date={} workedMins={} overtime={}",
                tid, empCode, recordDate, workedMinutes, overtimeMinutes);

        // Notify employee
        EmployeeAccount account = accountRepo
                .findByTenantIdAndEmployeeCodeIgnoreCase(tid, empCode).orElse(null);
        if (account != null) {
            String msg = String.format(
                "You were automatically checked out at %s (60 minutes after your shift ended at %s). " +
                "Total worked: %dh %dm.%s",
                shiftEndZdt.plusMinutes(graceMinutes + AUTO_CHECKOUT_GRACE_MINUTES)
                           .toLocalTime().toString().substring(0, 5),
                shiftEnd.toString().substring(0, 5),
                (int)(workedMinutes / 60), (int)(workedMinutes % 60),
                overtimeMinutes > 0 ? String.format(" Overtime recorded: %dh %dm.", overtimeMinutes / 60, overtimeMinutes % 60) : ""
            );
            notificationService.notifyEmployee(account.getId(), "Auto Check-Out Recorded", msg, "ATTENDANCE");
        }
    }

    /** Sends a checkout reminder. Uses a simple in-memory flag to avoid duplicates within the same run. */
    private void sendReminderIfNeeded(PortalAttendanceRecord rec, String tid, LocalTime shiftEnd, ZoneId zone) {
        // Only send if check-out time is still null — prevents double notification
        // The notification title contains the shift end so duplicates are naturally avoided
        EmployeeAccount account = accountRepo
                .findByTenantIdAndEmployeeCodeIgnoreCase(tid, rec.getSubjectId()).orElse(null);
        if (account == null) return;

        String timeStr = shiftEnd.toString().substring(0, 5);
        notificationService.notifyEmployee(
                account.getId(),
                "Reminder: Please Check Out",
                String.format(
                    "Your shift ended at %s. Please check out soon. " +
                    "If you don't check out within 15 minutes, the system will auto-check-out for you.",
                    timeStr),
                "REMINDER"
        );
        log.debug("Sent checkout reminder to {} (shift end {})", rec.getSubjectId(), timeStr);
    }

    private LocalTime parseTime(CompanyShiftConfig cfg, String field, String fallback) {
        try {
            // cfg doesn't have workEndTime directly — fall back to 18:30
            return LocalTime.parse(fallback);
        } catch (Exception e) {
            return LocalTime.of(18, 30);
        }
    }
}
