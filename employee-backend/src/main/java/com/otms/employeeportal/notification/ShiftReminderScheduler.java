package com.otms.employeeportal.notification;

import com.otms.employeeportal.attendance.PortalAttendanceRepository;
import com.otms.employeeportal.authentication.EmployeeAccount;
import com.otms.employeeportal.database.OtmsExistingDbService;
import com.otms.employeeportal.database.OtmsExistingDbService.ExistingEmployee;
import com.otms.employeeportal.database.OtmsExistingDbService.ExistingSettings;
import com.otms.employeeportal.employee.EmployeePreference;
import com.otms.employeeportal.employee.EmployeePreferenceRepository;
import com.otms.employeeportal.employee.EmployeeProfile;
import com.otms.employeeportal.employee.EmployeeProfileRepository;
import com.otms.employeeportal.settings.CompanyNotificationSettings;
import com.otms.employeeportal.settings.EmailDispatchService;
import com.otms.employeeportal.settings.TenantSettingsService;
import com.otms.employeeportal.shift.CompanyShiftConfig;
import com.otms.employeeportal.shift.EmployeeShiftAssignment;
import com.otms.employeeportal.shift.EmployeeShiftAssignmentRepository;
import com.otms.employeeportal.shift.ShiftService;
import com.otms.employeeportal.shift.WorkShift;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Component
public class ShiftReminderScheduler {

    private static final Logger log = LoggerFactory.getLogger(ShiftReminderScheduler.class);
    private static final DateTimeFormatter HHMM = DateTimeFormatter.ofPattern("HH:mm");

    private final EmployeeShiftAssignmentRepository assignmentRepository;
    private final PortalAttendanceRepository attendanceRepository;
    private final EmployeeProfileRepository profileRepository;
    private final EmployeePreferenceRepository preferenceRepository;
    private final ShiftReminderLogRepository reminderLogRepository;
    private final ShiftService shiftService;
    private final TenantSettingsService tenantSettingsService;
    private final NotificationService notificationService;
    private final EmailDispatchService emailDispatchService;
    private final OtmsExistingDbService existingDbService;

    public ShiftReminderScheduler(
            EmployeeShiftAssignmentRepository assignmentRepository,
            PortalAttendanceRepository attendanceRepository,
            EmployeeProfileRepository profileRepository,
            EmployeePreferenceRepository preferenceRepository,
            ShiftReminderLogRepository reminderLogRepository,
            ShiftService shiftService,
            TenantSettingsService tenantSettingsService,
            NotificationService notificationService,
            EmailDispatchService emailDispatchService,
            OtmsExistingDbService existingDbService) {
        this.assignmentRepository = assignmentRepository;
        this.attendanceRepository = attendanceRepository;
        this.profileRepository = profileRepository;
        this.preferenceRepository = preferenceRepository;
        this.reminderLogRepository = reminderLogRepository;
        this.shiftService = shiftService;
        this.tenantSettingsService = tenantSettingsService;
        this.notificationService = notificationService;
        this.emailDispatchService = emailDispatchService;
        this.existingDbService = existingDbService;
    }

    @Scheduled(cron = "0 * * * * *")
    public void runMinuteCheck() {
        processRemindersAt(Instant.now());
    }

    public void processRemindersAt(Instant referenceNow) {
        Map<String, List<EmployeeShiftAssignment>> byTenant = assignmentRepository.findAll().stream()
                .collect(Collectors.groupingBy(EmployeeShiftAssignment::getTenantId));

        for (var entry : byTenant.entrySet()) {
            String tenantId = OtmsExistingDbService.normalizeTenant(entry.getKey());
            CompanyNotificationSettings notifCfg = tenantSettingsService.getOrCreateNotificationSettings(tenantId);
            if (!notifCfg.isRemindersEnabled()) continue;
            if (!existingDbService.isTenantActive(tenantId)) continue;

            CompanyShiftConfig shiftCfg = shiftService.getOrCreateConfig(tenantId);
            ZoneId zone = shiftService.resolveZoneId(tenantId);
            ZonedDateTime nowTenant = ZonedDateTime.ofInstant(referenceNow, zone);
            LocalDate today = nowTenant.toLocalDate();

            ExistingSettings company = existingDbService.getCompanySettings(tenantId);
            int beforeStartMin = Math.max(1, notifCfg.getBeforeStartMinutes());
            int beforeEndMin = Math.max(1, notifCfg.getBeforeEndMinutes());

            for (EmployeeShiftAssignment assign : entry.getValue()) {
                EmployeeAccount acc = assign.getAccount();
                WorkShift shift = assign.getShift();
                if (acc == null || shift == null || !shift.isActive()) continue;
                if (!"ACTIVE".equalsIgnoreCase(acc.getAccountStatus())) continue;

                ExistingEmployee existing = existingDbService.findByExternalId(acc.getExternalEmployeeId()).orElse(null);
                if (existing != null && !"active".equalsIgnoreCase(existing.status())) continue;

                String employeeName = existing != null && existing.name() != null ? existing.name() : acc.getEmployeeCode();
                String employeeEmail = resolveEmail(acc, existing);
                EmployeePreference pref = preferenceRepository.findByAccountId(acc.getId()).orElse(null);

                // 1) Before Shift Starts Reminder (today's shift start)
                if (shiftService.isWorkingDay(shiftCfg, today)) {
                    ZonedDateTime shiftStart = ZonedDateTime.of(today, shift.getStartTime(), zone);
                    ZonedDateTime startTrigger = shiftStart.minusMinutes(beforeStartMin);
                    if (!nowTenant.isBefore(startTrigger) && nowTenant.isBefore(shiftStart)) {
                        boolean alreadyCheckedIn = attendanceRepository
                                .findByTenantIdAndSubjectTypeAndSubjectIdIgnoreCaseAndAttendanceDate(
                                        tenantId, "EMPLOYEE", acc.getEmployeeCode(), today)
                                .map(r -> r.getCheckInTime() != null)
                                .orElse(false);

                        if (!alreadyCheckedIn) {
                            String msg = "Reminder: Your shift starts in " + beforeStartMin
                                    + " minutes. Please complete your attendance Check-In.";
                            dispatchReminder(tenantId, acc, shift, today, "SHIFT_START",
                                    shift.getStartTime().format(HHMM), "Shift Start Reminder", msg,
                                    employeeName, employeeEmail, company.companyName(), shiftCfg.getTimezone(),
                                    notifCfg, pref);
                        }
                    }
                }

                // 2) Before Shift Ends Reminder (handles same-day and overnight shifts)
                LocalDate endShiftDate = today;
                if (shift.isOvernight()) {
                    // If shift is overnight (e.g. 22:00 - 07:00), morning end belongs to yesterday's shift
                    if (!nowTenant.toLocalTime().isAfter(shift.getEndTime().plusMinutes(5))) {
                        endShiftDate = today.minusDays(1);
                    }
                }
                if (shiftService.isWorkingDay(shiftCfg, endShiftDate)) {
                    ZonedDateTime shiftEnd = shift.isOvernight()
                            ? ZonedDateTime.of(endShiftDate.plusDays(1), shift.getEndTime(), zone)
                            : ZonedDateTime.of(endShiftDate, shift.getEndTime(), zone);
                    ZonedDateTime endTrigger = shiftEnd.minusMinutes(beforeEndMin);

                    if (!nowTenant.isBefore(endTrigger) && nowTenant.isBefore(shiftEnd)) {
                        boolean alreadyCheckedOut = attendanceRepository
                                .findByTenantIdAndSubjectTypeAndSubjectIdIgnoreCaseAndAttendanceDate(
                                        tenantId, "EMPLOYEE", acc.getEmployeeCode(), endShiftDate)
                                .map(r -> r.getCheckOutTime() != null)
                                .orElse(false);

                        if (!alreadyCheckedOut) {
                            String msg = "Reminder: Your shift ends in " + beforeEndMin
                                    + " minutes. Please remember to complete your Check-Out.";
                            dispatchReminder(tenantId, acc, shift, endShiftDate, "SHIFT_END",
                                    shift.getEndTime().format(HHMM), "Shift End Reminder", msg,
                                    employeeName, employeeEmail, company.companyName(), shiftCfg.getTimezone(),
                                    notifCfg, pref);
                        }
                    }
                }
            }
        }
    }

    private void dispatchReminder(
            String tenantId,
            EmployeeAccount acc,
            WorkShift shift,
            LocalDate shiftDate,
            String reminderType,
            String scheduledTime,
            String title,
            String message,
            String employeeName,
            String employeeEmail,
            String companyName,
            String timezone,
            CompanyNotificationSettings notifCfg,
            EmployeePreference pref) {

        boolean allowPortal = pref == null || pref.isPortalNotifications();
        boolean allowEmail = notifCfg.isEmailEnabled() && (pref == null || pref.isEmailNotifications());

        // Portal Channel
        if (allowPortal && !reminderLogRepository.existsByTenantIdAndAccountIdAndShiftIdAndShiftDateAndReminderTypeAndScheduledTimeAndChannel(
                tenantId, acc.getId(), shift.getId(), shiftDate, reminderType, scheduledTime, "PORTAL")) {
            try {
                notificationService.notifyEmployee(acc.getId(), title + " (" + shift.getName() + ")", message, "SHIFT_REMINDER");
                saveLog(tenantId, acc, shift, shiftDate, reminderType, scheduledTime, "PORTAL", "SENT", null, null);
            } catch (Exception ex) {
                saveLog(tenantId, acc, shift, shiftDate, reminderType, scheduledTime, "PORTAL", "FAILED", null, ex.getMessage());
            }
        }

        // Email Channel
        if (allowEmail && !reminderLogRepository.existsByTenantIdAndAccountIdAndShiftIdAndShiftDateAndReminderTypeAndScheduledTimeAndChannel(
                tenantId, acc.getId(), shift.getId(), shiftDate, reminderType, scheduledTime, "EMAIL")) {
            String html = "<p>Hello <strong>" + employeeName + "</strong>,</p>"
                    + "<p>" + message + "</p>"
                    + "<table style='border-collapse:collapse;margin-top:8px;'>"
                    + "<tr><td style='padding:4px 10px 4px 0;color:#64748b;'>Company:</td><td><strong>" + companyName + "</strong></td></tr>"
                    + "<tr><td style='padding:4px 10px 4px 0;color:#64748b;'>Employee ID:</td><td>" + acc.getEmployeeCode() + "</td></tr>"
                    + "<tr><td style='padding:4px 10px 4px 0;color:#64748b;'>Assigned Shift:</td><td>" + shift.getName()
                    + " (" + shift.getStartTime().format(HHMM) + " - " + shift.getEndTime().format(HHMM) + " " + timezone + ")</td></tr>"
                    + "</table>";
            var res = emailDispatchService.sendEmail(tenantId, employeeEmail, "[" + companyName + "] " + title, html, true);
            saveLog(tenantId, acc, shift, shiftDate, reminderType, scheduledTime, "EMAIL",
                    res.status(), employeeEmail, res.error());
        }
    }

    private void saveLog(
            String tenantId, EmployeeAccount acc, WorkShift shift, LocalDate shiftDate,
            String reminderType, String scheduledTime, String channel, String status,
            String recipientEmail, String errorMsg) {
        try {
            ShiftReminderLog row = new ShiftReminderLog();
            row.setTenantId(tenantId);
            row.setAccountId(acc.getId());
            row.setEmployeeCode(acc.getEmployeeCode());
            row.setShiftId(shift.getId());
            row.setShiftDate(shiftDate);
            row.setReminderType(reminderType);
            row.setScheduledTime(scheduledTime);
            row.setChannel(channel);
            row.setStatus(status);
            row.setRecipientEmail(recipientEmail);
            row.setErrorMessage(errorMsg != null ? errorMsg.substring(0, Math.min(480, errorMsg.length())) : null);
            reminderLogRepository.save(row);
        } catch (Exception ex) {
            log.debug("Could not persist reminder log: {}", ex.getMessage());
        }
    }

    private String resolveEmail(EmployeeAccount acc, ExistingEmployee existing) {
        if (existing != null && existing.email() != null && !existing.email().isBlank()) {
            return existing.email().trim();
        }
        return profileRepository.findByAccountId(acc.getId())
                .map(EmployeeProfile::getPersonalEmail)
                .filter(e -> e != null && !e.isBlank())
                .orElse(null);
    }
}
