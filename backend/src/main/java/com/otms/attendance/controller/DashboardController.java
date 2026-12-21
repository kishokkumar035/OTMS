package com.otms.attendance.controller;

import com.otms.attendance.model.AttendanceRecord;
import com.otms.attendance.model.Employee;
import com.otms.attendance.repository.AttendanceRepository;
import com.otms.attendance.repository.EmployeeRepository;
import com.otms.attendance.security.JwtAuthFilter.AuthPrincipal;
import com.otms.attendance.service.PortalSyncService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/dashboard")
public class DashboardController {

    private final EmployeeRepository employeeRepository;
    private final AttendanceRepository attendanceRepository;
    private final PortalSyncService portalSyncService;

    public DashboardController(EmployeeRepository employeeRepository,
                               AttendanceRepository attendanceRepository,
                               PortalSyncService portalSyncService) {
        this.employeeRepository  = employeeRepository;
        this.attendanceRepository = attendanceRepository;
        this.portalSyncService    = portalSyncService;
    }

    @GetMapping
    public Map<String, Object> getDashboard(
            @RequestParam(defaultValue = "7") int days,
            Authentication auth) {

        String tenantId = resolveTenant(auth);
        int safeDays    = Math.max(1, Math.min(days, 30));
        LocalDate today = LocalDate.now();
        String todayStr = today.toString();

        // ── Employee lists ─────────────────────────────────────────────────────
        List<Employee> allEmployees =
                employeeRepository.findByTenantIdOrderByEmployeeNumberAsc(tenantId);
        long totalEmployees   = allEmployees.size();
        long activeCount      = allEmployees.stream().filter(e -> "active".equals(e.getStatus())).count();
        long deactivatedCount = allEmployees.stream().filter(e -> "deactivated".equals(e.getStatus())).count();
        long terminatedCount  = allEmployees.stream().filter(e -> "terminated".equals(e.getStatus())).count();

        List<Employee> terminatedEmployees  = allEmployees.stream().filter(e -> "terminated".equals(e.getStatus())).toList();
        List<Employee> deactivatedEmployees = allEmployees.stream().filter(e -> "deactivated".equals(e.getStatus())).toList();
        List<Employee> activeEmployees      = allEmployees.stream().filter(e -> "active".equals(e.getStatus())).toList();

        // ── Today attendance: MongoDB base + PostgreSQL portal merge ───────────
        // MongoDB: keyed by Employee MongoDB _id
        List<AttendanceRecord> mongoToday = attendanceRepository.findByTenantIdAndDate(tenantId, todayStr);
        Map<String, String> mongoStatusByEmpId = mongoToday.stream()
                .filter(r -> r.getStatus() != null && !r.getStatus().isBlank())
                .collect(Collectors.toMap(AttendanceRecord::getEmployeeId, AttendanceRecord::getStatus, (a, b) -> a));

        // Portal (PostgreSQL via employee-backend): keyed by MongoDB _id AND by empCode
        Map<String, Map<String, Object>> portalToday =
                portalSyncService.fetchPortalEnhanced(todayStr, tenantId);

        // Count by merging both sources; portal wins for each employee
        long present = 0, absent = 0, permission = 0, halfday = 0, late = 0;
        for (Employee emp : activeEmployees) {
            String status = null;
            Map<String, Object> portal = portalToday.get(emp.getId());
            if (portal == null) portal = portalToday.get(emp.getEmpCode().toUpperCase());
            if (portal != null && portal.get("status") != null
                    && !portal.get("status").toString().isBlank()) {
                status = portal.get("status").toString();
            } else {
                status = mongoStatusByEmpId.get(emp.getId());
            }
            if (status == null) continue;
            switch (status) {
                case "present"    -> present++;
                case "absent"     -> absent++;
                case "permission" -> permission++;
                case "halfday"    -> halfday++;
                case "late"       -> late++;
            }
        }
        long marked    = present + absent + permission + halfday + late;
        long notMarked = Math.max(0L, activeCount - marked);

        Map<String, Object> todayAttendance = new LinkedHashMap<>();
        todayAttendance.put("present",    present);
        todayAttendance.put("absent",     absent);
        todayAttendance.put("permission", permission);
        todayAttendance.put("halfday",    halfday);
        todayAttendance.put("late",       late);
        todayAttendance.put("notMarked",  notMarked);

        // ── Last-N-days chart (uses MongoDB for history; portal for today) ─────
        LocalDate startDate = today.minusDays(safeDays - 1L);
        List<AttendanceRecord> rangeRecords = attendanceRepository
                .findByTenantIdAndDateBetweenOrderByDateDesc(tenantId, startDate.toString(), todayStr);

        Map<String, Map<String, Long>> byDate = new HashMap<>();
        for (AttendanceRecord r : rangeRecords) {
            if (r.getStatus() != null && !r.getStatus().isBlank()) {
                byDate.computeIfAbsent(r.getDate(), k -> new HashMap<>())
                      .merge(r.getStatus(), 1L, Long::sum);
            }
        }
        // Patch today's slot with the merged counts
        Map<String, Long> todayPatch = new HashMap<>();
        todayPatch.put("present",    present);
        todayPatch.put("absent",     absent);
        todayPatch.put("permission", permission);
        todayPatch.put("halfday",    halfday);
        todayPatch.put("late",       late);
        byDate.put(todayStr, todayPatch);

        DateTimeFormatter labelFmt = DateTimeFormatter.ofPattern("MM-dd");
        List<Map<String, Object>> lastNDays = new ArrayList<>();
        for (int i = safeDays - 1; i >= 0; i--) {
            LocalDate d    = today.minusDays(i);
            String dStr    = d.toString();
            Map<String, Long> counts = byDate.getOrDefault(dStr, Collections.emptyMap());
            Map<String, Object> point = new LinkedHashMap<>();
            point.put("date",       dStr);
            point.put("label",      d.format(labelFmt));
            point.put("present",    counts.getOrDefault("present",    0L));
            point.put("absent",     counts.getOrDefault("absent",     0L));
            point.put("permission", counts.getOrDefault("permission", 0L));
            point.put("halfday",    counts.getOrDefault("halfday",    0L));
            point.put("late",       counts.getOrDefault("late",       0L));
            lastNDays.add(point);
        }

        // ── Department distribution ────────────────────────────────────────────
        Map<String, Long> deptMap = allEmployees.stream()
                .filter(e -> e.getDepartment() != null && !e.getDepartment().isBlank())
                .collect(Collectors.groupingBy(Employee::getDepartment, Collectors.counting()));
        List<Map<String, Object>> departmentDistribution = deptMap.entrySet().stream()
                .map(en -> Map.<String, Object>of("department", en.getKey(), "count", en.getValue()))
                .toList();

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("today",         todayStr);
        response.put("tenantId",      tenantId);
        response.put("totalEmployees", totalEmployees);
        response.put("statusCounts",  Map.of(
                "active",      activeCount,
                "deactivated", deactivatedCount,
                "terminated",  terminatedCount));
        response.put("todayAttendance",       todayAttendance);
        response.put("last7Days",             lastNDays);
        response.put("terminatedEmployees",   terminatedEmployees);
        response.put("deactivatedEmployees",  deactivatedEmployees);
        response.put("departmentDistribution", departmentDistribution);
        return response;
    }

    private String resolveTenant(Authentication auth) {
        if (auth != null && auth.getPrincipal() instanceof AuthPrincipal p && p.tenantId() != null) {
            return p.tenantId();
        }
        return "TNT-DEFAULT";
    }
}
