package com.otms.employeeportal.shift;

import com.otms.employeeportal.audit.AuditService;
import com.otms.employeeportal.authentication.EmployeeAccount;
import com.otms.employeeportal.authentication.EmployeeAccountRepository;
import com.otms.employeeportal.authentication.EmployeeAuthService;
import com.otms.employeeportal.database.OtmsExistingDbService;
import com.otms.employeeportal.exception.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
public class ShiftService {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");

    private final CompanyShiftConfigRepository configRepository;
    private final WorkShiftRepository shiftRepository;
    private final EmployeeShiftAssignmentRepository assignmentRepository;
    private final EmployeeAccountRepository accountRepository;
    private final EmployeeAuthService authService;
    private final AuditService auditService;

    public ShiftService(
            CompanyShiftConfigRepository configRepository,
            WorkShiftRepository shiftRepository,
            EmployeeShiftAssignmentRepository assignmentRepository,
            EmployeeAccountRepository accountRepository,
            EmployeeAuthService authService,
            AuditService auditService) {
        this.configRepository = configRepository;
        this.shiftRepository = shiftRepository;
        this.assignmentRepository = assignmentRepository;
        this.accountRepository = accountRepository;
        this.authService = authService;
        this.auditService = auditService;
    }

    public CompanyShiftConfig getOrCreateConfig(String tenantId) {
        String tid = OtmsExistingDbService.normalizeTenant(tenantId);
        return configRepository.findByTenantId(tid).orElseGet(() -> {
            CompanyShiftConfig cfg = new CompanyShiftConfig();
            cfg.setTenantId(tid);
            return configRepository.save(cfg);
        });
    }

    public ZoneId resolveZoneId(String tenantId) {
        CompanyShiftConfig cfg = getOrCreateConfig(tenantId);
        try {
            return ZoneId.of(cfg.getTimezone());
        } catch (Exception e) {
            return ZoneId.of("Asia/Kolkata");
        }
    }

    public boolean isWorkingDay(CompanyShiftConfig cfg, LocalDate date) {
        String iso = date.toString();
        if (cfg.getHolidays() != null && !cfg.getHolidays().isBlank()) {
            Set<String> holidays = parseCsvSet(cfg.getHolidays());
            if (holidays.contains(iso)) return false;
        }
        String dayShort = date.getDayOfWeek().name().substring(0, 3);
        Set<String> offs = parseCsvSet(cfg.getWeeklyOffs());
        if (offs.contains(dayShort)) return false;
        Set<String> working = parseCsvSet(cfg.getWorkingDays());
        return working.isEmpty() || working.contains(dayShort);
    }

    @Transactional
    public CompanyShiftConfig updateConfig(
            String tenantId,
            String timezone,
            List<String> workingDays,
            List<String> weeklyOffs,
            List<String> holidays,
            Integer lateGraceMinutes,
            Integer overtimeGraceMinutes,
            String adminUsername) {
        String tid = OtmsExistingDbService.normalizeTenant(tenantId);
        CompanyShiftConfig cfg = getOrCreateConfig(tid);
        if (timezone != null && !timezone.isBlank()) {
            try {
                ZoneId.of(timezone.trim());
                cfg.setTimezone(timezone.trim());
            } catch (Exception ex) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_TIMEZONE", "Invalid IANA timezone: " + timezone);
            }
        }
        if (workingDays != null) {
            cfg.setWorkingDays(String.join(",", workingDays.stream().map(s -> s.trim().toUpperCase()).filter(s -> !s.isEmpty()).toList()));
        }
        if (weeklyOffs != null) {
            cfg.setWeeklyOffs(String.join(",", weeklyOffs.stream().map(s -> s.trim().toUpperCase()).filter(s -> !s.isEmpty()).toList()));
        }
        if (holidays != null) {
            cfg.setHolidays(String.join(",", holidays.stream().map(String::trim).filter(s -> !s.isEmpty()).toList()));
        }
        if (lateGraceMinutes != null && lateGraceMinutes >= 0 && lateGraceMinutes <= 180) {
            cfg.setLateGraceMinutes(lateGraceMinutes);
        }
        if (overtimeGraceMinutes != null && overtimeGraceMinutes >= 0 && overtimeGraceMinutes <= 240) {
            cfg.setOvertimeGraceMinutes(overtimeGraceMinutes);
        }
        cfg.setUpdatedAt(Instant.now());
        CompanyShiftConfig saved = configRepository.save(cfg);

        auditService.log(tid, null, "CONFIG", tid, LocalDate.now(), "SHIFT_CONFIG_UPDATED",
                null, saved.getTimezone(), null, null, null, null,
                "WorkingDays=" + saved.getWorkingDays() + ", Offs=" + saved.getWeeklyOffs(),
                adminUsername, "ADMIN", null, null, null, null, null);
        return saved;
    }

    @Transactional
    public List<WorkShift> listShifts(String tenantId) {
        String tid = OtmsExistingDbService.normalizeTenant(tenantId);
        List<WorkShift> shifts = shiftRepository.findByTenantIdOrderByStartTimeAsc(tid);
        if (shifts.isEmpty()) {
            shifts = seedDefaultShifts(tid);
        }
        return shifts;
    }

    private List<WorkShift> seedDefaultShifts(String tid) {
        List<WorkShift> created = new ArrayList<>();
        created.add(createShiftInternal(tid, "Morning", LocalTime.of(9, 0), LocalTime.of(18, 0), 15, true));
        created.add(createShiftInternal(tid, "Afternoon", LocalTime.of(14, 0), LocalTime.of(23, 0), 15, true));
        created.add(createShiftInternal(tid, "Night", LocalTime.of(22, 0), LocalTime.of(7, 0), 15, true));
        return created;
    }

    private WorkShift createShiftInternal(String tid, String name, LocalTime start, LocalTime end, int grace, boolean active) {
        WorkShift s = new WorkShift();
        s.setTenantId(tid);
        s.setName(name);
        s.setStartTime(start);
        s.setEndTime(end);
        s.setOvernight(!end.isAfter(start));
        s.setGraceMinutes(grace);
        s.setActive(active);
        return shiftRepository.save(s);
    }

    @Transactional
    public WorkShift createShift(String tenantId, String name, String startStr, String endStr, Integer graceMinutes, Boolean active, String adminUsername) {
        String tid = OtmsExistingDbService.normalizeTenant(tenantId);
        if (name == null || name.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Shift name is required.");
        }
        String cleanName = name.trim();
        if (shiftRepository.findByTenantIdAndNameIgnoreCase(tid, cleanName).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "SHIFT_EXISTS", "A shift named '" + cleanName + "' already exists.");
        }
        LocalTime start = parseTime(startStr);
        LocalTime end = parseTime(endStr);
        WorkShift shift = createShiftInternal(
                tid, cleanName, start, end,
                graceMinutes != null ? graceMinutes : 15,
                active == null || active);

        auditService.log(tid, null, "SHIFT", cleanName, LocalDate.now(), "SHIFT_CREATED",
                null, start + "-" + end, null, null, null, null,
                "Overnight=" + shift.isOvernight(), adminUsername, "ADMIN", null, null, null, null, null);
        return shift;
    }

    @Transactional
    public WorkShift updateShift(String tenantId, Long id, String name, String startStr, String endStr, Integer graceMinutes, Boolean active, String adminUsername) {
        String tid = OtmsExistingDbService.normalizeTenant(tenantId);
        WorkShift shift = shiftRepository.findByIdAndTenantId(id, tid)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Shift not found."));
        if (name != null && !name.isBlank()) {
            String cleanName = name.trim();
            shiftRepository.findByTenantIdAndNameIgnoreCase(tid, cleanName).ifPresent(other -> {
                if (!other.getId().equals(shift.getId())) {
                    throw new ApiException(HttpStatus.CONFLICT, "SHIFT_EXISTS", "Shift name '" + cleanName + "' is already used.");
                }
            });
            shift.setName(cleanName);
        }
        if (startStr != null && !startStr.isBlank()) {
            shift.setStartTime(parseTime(startStr));
        }
        if (endStr != null && !endStr.isBlank()) {
            shift.setEndTime(parseTime(endStr));
        }
        shift.setOvernight(!shift.getEndTime().isAfter(shift.getStartTime()));
        if (graceMinutes != null && graceMinutes >= 0) {
            shift.setGraceMinutes(graceMinutes);
        }
        if (active != null) {
            shift.setActive(active);
        }
        shift.setUpdatedAt(Instant.now());
        WorkShift saved = shiftRepository.save(shift);

        auditService.log(tid, null, "SHIFT", saved.getName(), LocalDate.now(), "SHIFT_UPDATED",
                null, saved.getStartTime() + "-" + saved.getEndTime(), null, null, null, null,
                "Overnight=" + saved.isOvernight() + ", Active=" + saved.isActive(),
                adminUsername, "ADMIN", null, null, null, null, null);
        return saved;
    }

    @Transactional
    public void deleteShift(String tenantId, Long id, String adminUsername) {
        String tid = OtmsExistingDbService.normalizeTenant(tenantId);
        WorkShift shift = shiftRepository.findByIdAndTenantId(id, tid)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Shift not found."));
        List<EmployeeShiftAssignment> assigned = assignmentRepository.findByTenantIdAndShiftId(tid, id);
        if (!assigned.isEmpty()) {
            assignmentRepository.deleteAll(assigned);
        }
        shiftRepository.delete(shift);
        auditService.log(tid, null, "SHIFT", shift.getName(), LocalDate.now(), "SHIFT_DELETED",
                shift.getName(), null, null, null, null, null,
                "Removed shift and cleared " + assigned.size() + " assignment(s)",
                adminUsername, "ADMIN", null, null, null, null, null);
    }

    @Transactional
    public Map<String, Object> assignEmployeeToShift(String tenantId, String employeeCode, Long shiftId, String adminUsername) {
        String tid = OtmsExistingDbService.normalizeTenant(tenantId);
        EmployeeAccount account = authService.resolveAccountByLoginId(tid, employeeCode)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Employee portal account not found: " + employeeCode));

        WorkShift shift = shiftRepository.findByIdAndTenantId(shiftId, tid)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Shift not found."));

        EmployeeShiftAssignment assignment = assignmentRepository.findByAccountId(account.getId())
                .orElseGet(EmployeeShiftAssignment::new);
        String prevShift = assignment.getShift() != null ? assignment.getShift().getName() : null;
        assignment.setTenantId(tid);
        assignment.setAccount(account);
        assignment.setEmployeeCode(account.getEmployeeCode());
        assignment.setShift(shift);
        assignment.setAssignedByAdmin(adminUsername);
        assignment.setUpdatedAt(Instant.now());
        assignmentRepository.save(assignment);

        auditService.log(tid, null, "EMPLOYEE", account.getEmployeeCode(), LocalDate.now(), "SHIFT_ASSIGNED",
                prevShift, shift.getName(), null, null, null, null,
                "Assigned to shift " + shift.getName() + " (" + shift.getStartTime() + "-" + shift.getEndTime() + ")",
                adminUsername, "ADMIN", null, null, null, null, null);

        return Map.of(
                "message", account.getEmployeeCode() + " assigned to " + shift.getName() + " shift.",
                "employeeCode", account.getEmployeeCode(),
                "shiftId", shift.getId(),
                "shiftName", shift.getName(),
                "startTime", shift.getStartTime().format(TIME_FMT),
                "endTime", shift.getEndTime().format(TIME_FMT),
                "overnight", shift.isOvernight()
        );
    }

    public List<Map<String, Object>> listAssignments(String tenantId) {
        String tid = OtmsExistingDbService.normalizeTenant(tenantId);
        return assignmentRepository.findByTenantId(tid).stream()
                .map(a -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("accountId", a.getAccount().getId());
                    m.put("employeeCode", a.getEmployeeCode());
                    m.put("shiftId", a.getShift().getId());
                    m.put("shiftName", a.getShift().getName());
                    m.put("startTime", a.getShift().getStartTime().format(TIME_FMT));
                    m.put("endTime", a.getShift().getEndTime().format(TIME_FMT));
                    m.put("overnight", a.getShift().isOvernight());
                    m.put("assignedByAdmin", a.getAssignedByAdmin());
                    m.put("updatedAt", a.getUpdatedAt());
                    return m;
                })
                .toList();
    }

    public Optional<WorkShift> resolveAssignedShift(String tenantId, String employeeCode) {
        String tid = OtmsExistingDbService.normalizeTenant(tenantId);
        return assignmentRepository.findByTenantIdAndEmployeeCodeIgnoreCase(tid, employeeCode)
                .map(EmployeeShiftAssignment::getShift)
                .filter(WorkShift::isActive);
    }

    public Map<String, Object> getEmployeeShiftInfo(String tenantId, Long accountId, int beforeStartMin, int beforeEndMin) {
        String tid = OtmsExistingDbService.normalizeTenant(tenantId);
        CompanyShiftConfig cfg = getOrCreateConfig(tid);
        ZoneId zone = resolveZoneId(tid);
        ZonedDateTime nowZdt = ZonedDateTime.now(zone);

        Optional<EmployeeShiftAssignment> assignOpt = assignmentRepository.findByAccountId(accountId);
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("timezone", cfg.getTimezone());
        res.put("workingDays", parseCsvList(cfg.getWorkingDays()));
        res.put("weeklyOffs", parseCsvList(cfg.getWeeklyOffs()));
        res.put("isWorkingDayToday", isWorkingDay(cfg, nowZdt.toLocalDate()));

        if (assignOpt.isEmpty() || !assignOpt.get().getShift().isActive()) {
            res.put("assigned", false);
            res.put("shift", null);
            res.put("upcomingReminders", List.of());
            return res;
        }

        WorkShift shift = assignOpt.get().getShift();
        Map<String, Object> shiftMap = new LinkedHashMap<>();
        shiftMap.put("id", shift.getId());
        shiftMap.put("name", shift.getName());
        shiftMap.put("startTime", shift.getStartTime().format(TIME_FMT));
        shiftMap.put("endTime", shift.getEndTime().format(TIME_FMT));
        shiftMap.put("overnight", shift.isOvernight());
        shiftMap.put("graceMinutes", shift.getGraceMinutes());
        res.put("assigned", true);
        res.put("shift", shiftMap);

        // Compute next upcoming start/end reminders
        List<Map<String, Object>> reminders = new ArrayList<>();
        LocalDate today = nowZdt.toLocalDate();
        ZonedDateTime nextStart = ZonedDateTime.of(today, shift.getStartTime(), zone);
        if (nextStart.minusMinutes(beforeStartMin).isBefore(nowZdt)) {
            nextStart = nextStart.plusDays(1);
        }
        ZonedDateTime startReminderAt = nextStart.minusMinutes(beforeStartMin);

        ZonedDateTime nextEnd = shift.isOvernight()
                ? ZonedDateTime.of(today.plusDays(1), shift.getEndTime(), zone)
                : ZonedDateTime.of(today, shift.getEndTime(), zone);
        if (shift.isOvernight() && ZonedDateTime.of(today, shift.getEndTime(), zone).minusMinutes(beforeEndMin).isAfter(nowZdt)) {
            nextEnd = ZonedDateTime.of(today, shift.getEndTime(), zone);
        } else if (nextEnd.minusMinutes(beforeEndMin).isBefore(nowZdt)) {
            nextEnd = nextEnd.plusDays(1);
        }
        ZonedDateTime endReminderAt = nextEnd.minusMinutes(beforeEndMin);

        reminders.add(Map.of(
                "type", "SHIFT_START",
                "title", "Before Shift Starts",
                "reminderAt", startReminderAt.toInstant().toString(),
                "localTime", startReminderAt.toLocalTime().format(TIME_FMT),
                "date", startReminderAt.toLocalDate().toString(),
                "message", "Reminder: Your shift starts in " + beforeStartMin + " minutes. Please complete your attendance Check-In."
        ));
        reminders.add(Map.of(
                "type", "SHIFT_END",
                "title", "Before Shift Ends",
                "reminderAt", endReminderAt.toInstant().toString(),
                "localTime", endReminderAt.toLocalTime().format(TIME_FMT),
                "date", endReminderAt.toLocalDate().toString(),
                "message", "Reminder: Your shift ends in " + beforeEndMin + " minutes. Please remember to complete your Check-Out."
        ));
        res.put("upcomingReminders", reminders);
        return res;
    }

    public static Map<String, Object> toShiftDto(WorkShift s) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", s.getId());
        m.put("tenantId", s.getTenantId());
        m.put("name", s.getName());
        m.put("startTime", s.getStartTime().format(TIME_FMT));
        m.put("endTime", s.getEndTime().format(TIME_FMT));
        m.put("overnight", s.isOvernight());
        m.put("graceMinutes", s.getGraceMinutes());
        m.put("active", s.isActive());
        m.put("createdAt", s.getCreatedAt());
        m.put("updatedAt", s.getUpdatedAt());
        return m;
    }

    public static Map<String, Object> toConfigDto(CompanyShiftConfig cfg) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("tenantId", cfg.getTenantId());
        m.put("timezone", cfg.getTimezone());
        m.put("workingDays", parseCsvList(cfg.getWorkingDays()));
        m.put("weeklyOffs", parseCsvList(cfg.getWeeklyOffs()));
        m.put("holidays", parseCsvList(cfg.getHolidays()));
        m.put("lateGraceMinutes", cfg.getLateGraceMinutes());
        m.put("overtimeGraceMinutes", cfg.getOvertimeGraceMinutes());
        m.put("updatedAt", cfg.getUpdatedAt());
        return m;
    }

    private LocalTime parseTime(String raw) {
        try {
            String trimmed = raw.trim();
            if (trimmed.length() == 5) return LocalTime.parse(trimmed, TIME_FMT);
            return LocalTime.parse(trimmed);
        } catch (Exception e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_TIME", "Invalid time format (expected HH:mm): " + raw);
        }
    }

    private static Set<String> parseCsvSet(String raw) {
        if (raw == null || raw.isBlank()) return Set.of();
        Set<String> set = new HashSet<>();
        for (String part : raw.split(",")) {
            String t = part.trim().toUpperCase();
            if (!t.isEmpty()) set.add(t);
        }
        return set;
    }

    private static List<String> parseCsvList(String raw) {
        if (raw == null || raw.isBlank()) return List.of();
        List<String> list = new ArrayList<>();
        for (String part : raw.split(",")) {
            String t = part.trim();
            if (!t.isEmpty()) list.add(t);
        }
        return list;
    }
}
