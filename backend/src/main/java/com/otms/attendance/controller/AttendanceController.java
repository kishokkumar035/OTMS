package com.otms.attendance.controller;

import com.otms.attendance.dto.Dtos.AttendanceBulkRequest;
import com.otms.attendance.dto.Dtos.AttendanceItemRequest;
import com.otms.attendance.dto.Dtos.KioskCheckInRequest;
import com.otms.attendance.dto.Dtos.KioskPinVerifyRequest;
import com.otms.attendance.model.AttendanceRecord;
import com.otms.attendance.model.CompanySettings;
import com.otms.attendance.model.Employee;
import com.otms.attendance.repository.AttendanceRepository;
import com.otms.attendance.repository.CompanySettingsRepository;
import com.otms.attendance.repository.EmployeeRepository;
import com.otms.attendance.security.JwtAuthFilter.AuthPrincipal;
import com.otms.attendance.service.PortalSyncService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api")
public class AttendanceController {

    private static final Set<String> VALID_STATUSES = Set.of("present", "absent", "permission", "halfday", "late");

    private final EmployeeRepository employeeRepository;
    private final AttendanceRepository attendanceRepository;
    private final CompanySettingsRepository settingsRepository;
    private final PasswordEncoder passwordEncoder;
    private final PortalSyncService portalSyncService;

    public AttendanceController(EmployeeRepository employeeRepository,
                                AttendanceRepository attendanceRepository,
                                CompanySettingsRepository settingsRepository,
                                PasswordEncoder passwordEncoder,
                                PortalSyncService portalSyncService) {
        this.employeeRepository = employeeRepository;
        this.attendanceRepository = attendanceRepository;
        this.settingsRepository = settingsRepository;
        this.passwordEncoder = passwordEncoder;
        this.portalSyncService = portalSyncService;
    }

    @GetMapping("/attendance")
    public Map<String, Object> getByDate(@RequestParam(required = false) String date, Authentication auth) {
        String tenantId = resolveTenant(auth);
        String todayStr = LocalDate.now().toString();
        String targetDate = (date != null && !date.isBlank()) ? date : todayStr;
        boolean pastDate = targetDate.compareTo(todayStr) < 0;

        List<Employee> activeEmployees = employeeRepository.findByTenantIdAndStatusOrderByNameAsc(tenantId, "active");
        Map<String, AttendanceRecord> recordMap = attendanceRepository.findByTenantIdAndDate(tenantId, targetDate).stream()
                .collect(Collectors.toMap(AttendanceRecord::getEmployeeId, Function.identity(), (a, b) -> b));

        // ── Merge portal (PostgreSQL) data ────────────────────────────────────
        // Fetch GPS check-in/check-out times and portal-entered statuses from
        // employee-backend.  This makes Attendance Table show the same data as
        // Attendance Management.  Fetched asynchronously; falls back to empty map
        // if employee-backend is unreachable.
        Map<String, Map<String, Object>> portalData =
                portalSyncService.fetchPortalEnhanced(targetDate, tenantId);

        int present = 0, absent = 0, permission = 0, halfday = 0, late = 0;
        List<Map<String, Object>> rows = new ArrayList<>();

        for (Employee emp : activeEmployees) {
            AttendanceRecord rec = recordMap.get(emp.getId());

            // Portal record is looked up by MongoDB id first, then by empCode
            Map<String, Object> portal = portalData.get(emp.getId());
            if (portal == null) portal = portalData.get(emp.getEmpCode().toUpperCase());

            // Status: prefer portal (more authoritative GPS/portal status) over MongoDB
            // but fall back to MongoDB if portal has no record for this employee
            String status;
            if (portal != null && portal.get("status") != null && !portal.get("status").toString().isBlank()) {
                status = portal.get("status").toString();
            } else {
                status = rec != null ? rec.getStatus() : "";
            }

            String remarks = rec != null && rec.getRemarks() != null ? rec.getRemarks() : "";

            // Check-in time: prefer portal Instant (ISO string), fall back to MongoDB HH:mm:ss
            String checkInTime = null;
            if (portal != null && portal.get("checkInTime") != null) {
                // Portal stores Instant — format to HH:mm for display
                checkInTime = formatInstantToTime(portal.get("checkInTime").toString());
            } else if (rec != null) {
                checkInTime = rec.getCheckInTime();
            }

            // Check-out time (only available from portal)
            String checkOutTime = null;
            if (portal != null && portal.get("checkOutTime") != null) {
                checkOutTime = formatInstantToTime(portal.get("checkOutTime").toString());
            }

            switch (status) {
                case "present" -> present++;
                case "absent"  -> absent++;
                case "permission" -> permission++;
                case "halfday" -> halfday++;
                case "late"    -> late++;
            }

            Map<String, Object> row = new LinkedHashMap<>();
            row.put("employeeId",    emp.getId());
            row.put("employeeNumber", emp.getEmployeeNumber());
            row.put("empCode",       emp.getEmpCode());
            row.put("name",          emp.getName());
            row.put("department",    emp.getDepartment());
            row.put("role",          emp.getRole());
            row.put("status",        status);
            row.put("remarks",       remarks);
            row.put("checkInTime",   checkInTime);
            row.put("checkOutTime",  checkOutTime);
            // Portal enrichment fields — shown if portal has data
            if (portal != null) {
                row.put("gpsVerified",         portal.getOrDefault("gpsVerified", false));
                row.put("source",              portal.getOrDefault("source", ""));
                row.put("totalWorkingMinutes", portal.getOrDefault("totalWorkingMinutes", null));
                row.put("verificationStatus",  portal.getOrDefault("verificationStatus", ""));
                row.put("shiftName",           portal.getOrDefault("shiftName", ""));
            }
            rows.add(row);
        }

        int total = activeEmployees.size();
        int marked = present + absent + permission + halfday + late;
        int notMarked = Math.max(0, total - marked);

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("totalEmployees", total);
        summary.put("present",    present);
        summary.put("absent",     absent);
        summary.put("permission", permission);
        summary.put("halfday",    halfday);
        summary.put("late",       late);
        summary.put("notMarked",  notMarked);

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("date",     targetDate);
        res.put("today",    todayStr);
        res.put("pastDate", pastDate);
        res.put("summary",  summary);
        res.put("records",  rows);
        return res;
    }

    /** Formats an ISO-8601 Instant string to "HH:mm" for display in Attendance Table. */
    private String formatInstantToTime(String isoInstant) {
        if (isoInstant == null || isoInstant.isBlank()) return null;
        try {
            java.time.Instant instant = java.time.Instant.parse(isoInstant);
            // Use IST (Asia/Kolkata) — same timezone the portal uses
            java.time.ZonedDateTime zdt = instant.atZone(java.time.ZoneId.of("Asia/Kolkata"));
            return zdt.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss"));
        } catch (Exception e) {
            // If it's already a time string like "09:30:00", return as-is
            return isoInstant.length() >= 5 ? isoInstant.substring(0, 8) : isoInstant;
        }
    }

    @PostMapping("/attendance/bulk")
    public ResponseEntity<?> saveBulk(@RequestBody AttendanceBulkRequest req, Authentication auth) {
        String tenantId = resolveTenant(auth);
        String todayStr = LocalDate.now().toString();
        String targetDate = (req.date() != null && !req.date().isBlank()) ? req.date() : todayStr;

        if (targetDate.compareTo(todayStr) < 0) {
            return ResponseEntity.badRequest().body(Map.of("message", "Attendance for past dates is locked."));
        }

        int savedCount = 0;
        List<Map<String, Object>> savedItems = new ArrayList<>();  // for portal sync

        if (req.items() != null) {
            for (AttendanceItemRequest item : req.items()) {
                if (item.employeeId() == null || item.status() == null || !VALID_STATUSES.contains(item.status())) continue;

                // Fetch employee to get empCode for portal sync
                Employee emp = employeeRepository.findByIdAndTenantId(item.employeeId(), tenantId).orElse(null);

                AttendanceRecord rec = attendanceRepository
                        .findByTenantIdAndEmployeeIdAndDate(tenantId, item.employeeId(), targetDate)
                        .orElseGet(AttendanceRecord::new);
                rec.setTenantId(tenantId);
                rec.setEmployeeId(item.employeeId());
                rec.setDate(targetDate);
                rec.setStatus(item.status());
                rec.setRemarks(item.remarks() != null ? item.remarks().trim() : "");
                rec.setUpdatedAt(Instant.now());
                attendanceRepository.save(rec);
                savedCount++;

                // Build item for portal sync
                Map<String, Object> syncItem = new LinkedHashMap<>();
                syncItem.put("employeeId", item.employeeId());
                syncItem.put("empCode",    emp != null ? emp.getEmpCode() : null);
                syncItem.put("status",     item.status());
                syncItem.put("remarks",    item.remarks() != null ? item.remarks().trim() : "");
                syncItem.put("checkInTime", null);  // no time info in bulk save
                savedItems.add(syncItem);
            }
        }

        // ── Fire-and-forget sync to employee-backend PostgreSQL ───────────────
        // Runs asynchronously — does not block the response or fail the main save
        if (!savedItems.isEmpty()) {
            portalSyncService.syncBulkToPortal(targetDate, tenantId, savedItems);
        }

        return ResponseEntity.ok(Map.of(
                "message", "Attendance saved successfully",
                "savedCount", savedCount,
                "date", targetDate
        ));
    }

    @GetMapping("/attendance/monthly")
    public Map<String, Object> getMonthly(
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month,
            @RequestParam(required = false) String employeeId,
            Authentication auth) {

        String tenantId = resolveTenant(auth);
        LocalDate now = LocalDate.now();
        int targetYear = year != null ? year : now.getYear();
        int targetMonth = month != null ? month : now.getMonthValue();
        YearMonth ym = YearMonth.of(targetYear, targetMonth);
        String startDate = ym.atDay(1).toString();
        String endDate = ym.atEndOfMonth().toString();

        List<Employee> allEmployees = employeeRepository.findByTenantIdOrderByEmployeeNumberAsc(tenantId);
        Map<String, Employee> empMap = allEmployees.stream().collect(Collectors.toMap(Employee::getId, Function.identity(), (a, b) -> a));
        List<Employee> activeEmployees = allEmployees.stream()
                .filter(e -> "active".equals(e.getStatus()))
                .sorted(Comparator.comparing(Employee::getName, String.CASE_INSENSITIVE_ORDER))
                .toList();

        List<AttendanceRecord> monthRecords = attendanceRepository
                .findByTenantIdAndDateBetweenOrderByDateDesc(tenantId, startDate, endDate);
        Map<String, List<AttendanceRecord>> byEmployee = monthRecords.stream()
                .collect(Collectors.groupingBy(AttendanceRecord::getEmployeeId));

        List<Map<String, Object>> summaryList = new ArrayList<>();
        for (Employee emp : activeEmployees) {
            List<AttendanceRecord> recs = byEmployee.getOrDefault(emp.getId(), Collections.emptyList());
            long presentDays = recs.stream().filter(r -> "present".equals(r.getStatus())).count();
            long absentDays = recs.stream().filter(r -> "absent".equals(r.getStatus())).count();
            long halfDays = recs.stream().filter(r -> "halfday".equals(r.getStatus())).count();
            long permissionDays = recs.stream().filter(r -> "permission".equals(r.getStatus())).count();
            long lateDays = recs.stream().filter(r -> "late".equals(r.getStatus())).count();
            long totalCounted = presentDays + absentDays + halfDays;
            double percentage = totalCounted > 0 ? Math.round(((presentDays + halfDays) * 10000.0) / totalCounted) / 100.0 : 0.0;

            Map<String, Object> row = new LinkedHashMap<>();
            row.put("employeeId", emp.getId());
            row.put("empCode", emp.getEmpCode());
            row.put("name", emp.getName());
            row.put("department", emp.getDepartment());
            row.put("presentDays", presentDays);
            row.put("absentDays", absentDays);
            row.put("halfDays", halfDays);
            row.put("permissionDays", permissionDays);
            row.put("lateDays", lateDays);
            row.put("totalDays", totalCounted);
            row.put("percentage", percentage);
            summaryList.add(row);
        }

        List<Map<String, Object>> details = monthRecords.stream()
                .filter(r -> employeeId == null || employeeId.isBlank() || employeeId.equals(r.getEmployeeId()))
                .map(r -> {
                    Employee e = empMap.get(r.getEmployeeId());
                    Map<String, Object> d = new LinkedHashMap<>();
                    d.put("id", r.getId());
                    d.put("date", r.getDate());
                    d.put("employeeId", r.getEmployeeId());
                    d.put("name", e != null ? e.getName() : "Unknown");
                    d.put("department", e != null ? e.getDepartment() : "");
                    d.put("status", r.getStatus());
                    d.put("remarks", r.getRemarks() != null ? r.getRemarks() : "");
                    d.put("checkInTime", r.getCheckInTime());
                    return d;
                })
                .toList();

        return Map.of("year", targetYear, "month", targetMonth, "summary", summaryList, "details", details);
    }

    @PostMapping("/kiosk/verify-pin")
    public ResponseEntity<?> verifyKioskPin(@RequestBody KioskPinVerifyRequest req, Authentication auth) {
        String tenantId = resolveKioskTenant(req.tenantId(), auth);
        CompanySettings settings = loadSettings(tenantId);
        if (settings.isKioskPinConfigured()) {
            if (req.kioskPin() == null || !passwordEncoder.matches(req.kioskPin().trim(), settings.getKioskPinHash())) {
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("valid", false, "message", "Invalid Kiosk PIN."));
            }
        }
        return ResponseEntity.ok(Map.of(
                "valid", true,
                "tenantId", tenantId,
                "companyName", settings.getCompanyName(),
                "pinRequired", settings.isKioskPinConfigured()
        ));
    }

    @GetMapping("/kiosk/employees")
    public ResponseEntity<?> kioskList(
            @RequestParam(required = false) String tenantId,
            @RequestHeader(value = "X-Kiosk-Pin", required = false) String kioskPin,
            Authentication auth) {
        String resolvedTenant = resolveKioskTenant(tenantId, auth);
        CompanySettings settings = loadSettings(resolvedTenant);

        if (settings.isKioskPinConfigured() && !isAuthenticatedAdminForTenant(auth, resolvedTenant)) {
            if (kioskPin == null || !passwordEncoder.matches(kioskPin.trim(), settings.getKioskPinHash())) {
                return ResponseEntity.status(HttpStatus.LOCKED).body(Map.of(
                        "pinRequired", true,
                        "tenantId", resolvedTenant,
                        "companyName", settings.getCompanyName(),
                        "message", "Kiosk PIN required to unlock check-in terminal."
                ));
            }
        }

        String todayStr = LocalDate.now().toString();
        List<Employee> active = employeeRepository.findByTenantIdAndStatusOrderByNameAsc(resolvedTenant, "active");
        Map<String, AttendanceRecord> recordMap = attendanceRepository.findByTenantIdAndDate(resolvedTenant, todayStr).stream()
                .collect(Collectors.toMap(AttendanceRecord::getEmployeeId, Function.identity(), (a, b) -> b));

        List<Map<String, Object>> list = active.stream().map(emp -> {
            AttendanceRecord rec = recordMap.get(emp.getId());
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", emp.getId());
            item.put("empCode", emp.getEmpCode());
            item.put("name", emp.getName());
            item.put("department", emp.getDepartment());
            item.put("role", emp.getRole());
            item.put("todayStatus", rec != null ? rec.getStatus() : null);
            item.put("checkInTime", rec != null ? rec.getCheckInTime() : null);
            return item;
        }).toList();

        return ResponseEntity.ok(Map.of(
                "today", todayStr,
                "tenantId", resolvedTenant,
                "pinRequired", settings.isKioskPinConfigured(),
                "workStartTime", settings.getWorkStartTime(),
                "workEndTime", settings.getWorkEndTime(),
                "companyName", settings.getCompanyName(),
                "employees", list
        ));
    }

    @PostMapping("/kiosk/checkin")
    public ResponseEntity<?> kioskCheckIn(
            @RequestBody KioskCheckInRequest req,
            @RequestHeader(value = "X-Kiosk-Pin", required = false) String headerPin,
            Authentication auth) {
        if (req.employeeId() == null || req.employeeId().isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("message", "Employee is required."));
        }
        String tenantId = resolveKioskTenant(req.tenantId(), auth);
        CompanySettings settings = loadSettings(tenantId);
        String suppliedPin = (req.kioskPin() != null && !req.kioskPin().isBlank()) ? req.kioskPin() : headerPin;

        if (settings.isKioskPinConfigured() && !isAuthenticatedAdminForTenant(auth, tenantId)) {
            if (suppliedPin == null || !passwordEncoder.matches(suppliedPin.trim(), settings.getKioskPinHash())) {
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("message", "Invalid or missing Kiosk PIN."));
            }
        }

        Employee emp = employeeRepository.findByIdAndTenantId(req.employeeId(), tenantId).orElse(null);
        if (emp == null || !"active".equals(emp.getStatus())) {
            return ResponseEntity.badRequest().body(Map.of("message", "Active employee not found in this organization."));
        }

        LocalTime nowTime = LocalTime.now();
        LocalTime workStart = LocalTime.parse(
                settings.getWorkStartTime() != null && settings.getWorkStartTime().length() >= 5
                        ? settings.getWorkStartTime() : "09:30:00");

        String status = nowTime.isAfter(workStart) ? "late" : "present";
        String timeStr = nowTime.format(DateTimeFormatter.ofPattern("HH:mm:ss"));
        String todayStr = LocalDate.now().toString();

        AttendanceRecord rec = attendanceRepository.findByTenantIdAndEmployeeIdAndDate(tenantId, emp.getId(), todayStr)
                .orElseGet(AttendanceRecord::new);
        rec.setTenantId(tenantId);
        rec.setEmployeeId(emp.getId());
        rec.setDate(todayStr);
        rec.setStatus(status);
        rec.setCheckInTime(timeStr);
        rec.setRemarks(req.remarks() != null && !req.remarks().isBlank()
                ? req.remarks().trim() : "Smart Kiosk Check-In (" + timeStr + ")");
        rec.setUpdatedAt(Instant.now());
        attendanceRepository.save(rec);

        return ResponseEntity.ok(Map.of(
                "message", emp.getName() + " checked in as " + status.toUpperCase(),
                "employeeName", emp.getName(), "empCode", emp.getEmpCode(),
                "status", status, "checkInTime", timeStr, "date", todayStr));
    }

    private boolean isAuthenticatedAdminForTenant(Authentication auth, String tenantId) {
        if (auth != null && auth.getPrincipal() instanceof AuthPrincipal p) {
            return ("admin".equalsIgnoreCase(p.role()) || p.isSuperAdmin())
                    && tenantId.equalsIgnoreCase(p.tenantId());
        }
        return false;
    }

    private CompanySettings loadSettings(String tenantId) {
        return settingsRepository.findByTenantId(tenantId)
                .or(() -> "TNT-DEFAULT".equals(tenantId) ? settingsRepository.findById("default") : Optional.empty())
                .orElseGet(CompanySettings::new);
    }

    private String resolveKioskTenant(String requestedTenant, Authentication auth) {
        if (auth != null && auth.getPrincipal() instanceof AuthPrincipal p && p.tenantId() != null) {
            return p.tenantId();
        }
        return (requestedTenant != null && !requestedTenant.isBlank()) ? requestedTenant.trim().toUpperCase() : "TNT-DEFAULT";
    }

    private String resolveTenant(Authentication auth) {
        if (auth != null && auth.getPrincipal() instanceof AuthPrincipal p && p.tenantId() != null) {
            return p.tenantId();
        }
        return "TNT-DEFAULT";
    }
}
