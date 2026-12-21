package com.otms.employeeportal.adminintegration;

import com.otms.employeeportal.attendance.AttendanceEngineService;
import com.otms.employeeportal.common.Dtos.*;
import com.otms.employeeportal.database.OtmsExistingDbService;
import com.otms.employeeportal.exception.ApiException;
import com.otms.employeeportal.leave.LeaveApplication;
import com.otms.employeeportal.leave.LeaveService;
import com.otms.employeeportal.notification.NotificationService;
import com.otms.employeeportal.notification.ShiftReminderLogRepository;
import com.otms.employeeportal.security.JwtAuthFilter.AuthPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import javax.sql.DataSource;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin/emp-mgmt")
public class AdminIntegrationController {

    private final AdminIntegrationService adminService;
    private final AttendanceEngineService attendanceEngineService;
    private final LeaveService leaveService;
    private final NotificationService notificationService;
    private final ShiftReminderLogRepository reminderLogRepository;
    private final OtmsExistingDbService existingDbService;
    private final DataSource dataSource;

    public AdminIntegrationController(
            AdminIntegrationService adminService,
            AttendanceEngineService attendanceEngineService,
            LeaveService leaveService,
            NotificationService notificationService,
            ShiftReminderLogRepository reminderLogRepository,
            OtmsExistingDbService existingDbService,
            DataSource dataSource) {
        this.adminService = adminService;
        this.attendanceEngineService = attendanceEngineService;
        this.leaveService = leaveService;
        this.notificationService = notificationService;
        this.reminderLogRepository = reminderLogRepository;
        this.existingDbService = existingDbService;
        this.dataSource = dataSource;
    }

    /**
     * Customer-safe integration summary — exposes zero internal database names or infrastructure info.
     */
    @GetMapping("/integration-status")
    public ResponseEntity<?> integrationStatus(Authentication auth) {
        AuthPrincipal admin = requireAdmin(auth);
        String tid = admin.tenantId();
        return ResponseEntity.ok(Map.of(
                "serviceReady", true,
                "tenantId", tid,
                "employeeCount", existingDbService.findAllEmployeesByTenant(tid).size(),
                "unreadAdminNotifications", notificationService.countAdminUnread(tid)
        ));
    }

    /**
     * Platform Owner only: infrastructure health across employee portal and core datastores.
     */
    @GetMapping("/platform/system-health")
    public ResponseEntity<?> platformSystemHealth(Authentication auth) {
        requireSuperAdmin(auth);
        boolean pgUp = false;
        try (Connection c = dataSource.getConnection()) {
            pgUp = c.isValid(2);
        } catch (Exception ignored) {
            pgUp = false;
        }
        boolean mongoUp = existingDbService.isExistingDbReachable();
        return ResponseEntity.status(pgUp ? HttpStatus.OK : HttpStatus.SERVICE_UNAVAILABLE).body(Map.of(
                "status", (pgUp && mongoUp) ? "UP" : "DEGRADED",
                "employeeDatabase", pgUp ? "CONNECTED" : "DISCONNECTED",
                "coreDirectoryDatabase", mongoUp ? "CONNECTED" : "DISCONNECTED",
                "totalEmployeesAcrossTenants", existingDbService.findAllEmployees().size()
        ));
    }

    // --- Tenant-scoped Employee Data from Core Directory ---

    @GetMapping("/otms-employees")
    public ResponseEntity<?> listOtmsEmployeesWithAttendance(Authentication auth) {
        AuthPrincipal admin = requireAdmin(auth);
        return ResponseEntity.ok(existingDbService.findAllEmployeesWithAttendance(admin.tenantId()));
    }

    @GetMapping("/otms-employees/{mongoId}/attendance")
    public ResponseEntity<?> otmsEmployeeAttendance(
            @PathVariable String mongoId,
            Authentication auth) {
        AuthPrincipal admin = requireAdmin(auth);
        var emp = existingDbService.findByExternalId(mongoId).orElse(null);
        if (emp == null || !admin.tenantId().equalsIgnoreCase(OtmsExistingDbService.normalizeTenant(emp.tenantId()))) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Employee not found for this organization.");
        }
        var attendance = existingDbService.findAttendanceByEmployeeId(mongoId);
        return ResponseEntity.ok(Map.of(
                "employee", emp,
                "attendanceCount", attendance.size(),
                "attendance", attendance
        ));
    }

    // --- Employee Access & Unified List ---
    @GetMapping("/employees")
    public ResponseEntity<?> listUnifiedEmployees(Authentication auth) {
        AuthPrincipal admin = requireAdmin(auth);
        return ResponseEntity.ok(adminService.listUnifiedEmployees(admin.tenantId()));
    }

    @PostMapping("/accounts")
    public ResponseEntity<?> provisionAccount(
            @Valid @RequestBody ProvisionEmployeeAccountRequest req,
            Authentication auth) {
        AuthPrincipal admin = requireAdmin(auth);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(adminService.provisionEmployeeAccount(admin.tenantId(), req, admin.subjectCode()));
    }

    @PatchMapping("/accounts/{accountId}/status")
    public ResponseEntity<?> updateAccountStatus(
            @PathVariable Long accountId,
            @Valid @RequestBody AccountStatusRequest req,
            Authentication auth) {
        AuthPrincipal admin = requireAdmin(auth);
        return ResponseEntity.ok(adminService.updateAccountStatus(admin.tenantId(), accountId, req.status(), admin.subjectCode()));
    }

    @PostMapping("/accounts/{accountId}/reset-password")
    public ResponseEntity<?> resetPassword(
            @PathVariable Long accountId,
            @Valid @RequestBody ResetEmployeePasswordByAdminRequest req,
            Authentication auth) {
        AuthPrincipal admin = requireAdmin(auth);
        return ResponseEntity.ok(adminService.resetEmployeePasswordByAdmin(admin.tenantId(), accountId, req, admin.subjectCode()));
    }

    @GetMapping("/employees/{employeeCode}/attendance")
    public ResponseEntity<?> employeeAttendanceHistory(
            @PathVariable String employeeCode,
            Authentication auth) {
        AuthPrincipal admin = requireAdmin(auth);
        return ResponseEntity.ok(adminService.getIndividualEmployeeAttendance(admin.tenantId(), employeeCode));
    }

    // --- Workplace Locations & Assignments ---
    @GetMapping("/locations")
    public ResponseEntity<List<WorkplaceLocationDto>> listLocations(Authentication auth) {
        AuthPrincipal admin = requireAdmin(auth);
        return ResponseEntity.ok(adminService.listLocations(admin.tenantId()));
    }

    @PostMapping("/locations")
    public ResponseEntity<WorkplaceLocationDto> createLocation(
            @Valid @RequestBody WorkplaceLocationRequest req,
            Authentication auth) {
        AuthPrincipal admin = requireAdmin(auth);
        return ResponseEntity.status(HttpStatus.CREATED).body(adminService.createLocation(admin.tenantId(), req));
    }

    @PutMapping("/locations/{id}")
    public ResponseEntity<WorkplaceLocationDto> updateLocation(
            @PathVariable Long id,
            @Valid @RequestBody WorkplaceLocationRequest req,
            Authentication auth) {
        AuthPrincipal admin = requireAdmin(auth);
        return ResponseEntity.ok(adminService.updateLocation(admin.tenantId(), id, req));
    }

    @PostMapping("/locations/assign-employee")
    public ResponseEntity<?> assignEmployeeLocation(
            @Valid @RequestBody AssignWorkplaceRequest req,
            Authentication auth) {
        AuthPrincipal admin = requireAdmin(auth);
        String tid = admin.tenantId();
        var existing = existingDbService.findByEmployeeCode(tid, req.subjectId()).orElse(null);
        var loc = adminService.assignWorkplace(tid, "EMPLOYEE", req.subjectId(),
                existing != null ? existing.id() : null, req.locationId(), admin.subjectCode());
        return ResponseEntity.ok(Map.of("message", "Workplace assigned successfully.", "location", loc.getName()));
    }

    @PostMapping("/locations/assign-admin-self")
    public ResponseEntity<?> assignAdminSelfLocation(
            @RequestBody Map<String, Long> body,
            Authentication auth) {
        AuthPrincipal admin = requireAdmin(auth);
        Long locationId = body.get("locationId");
        if (locationId == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "locationId is required.");
        }
        var loc = adminService.assignWorkplace(admin.tenantId(), "ADMIN", admin.subjectCode(), admin.externalId(), locationId, admin.subjectCode());
        return ResponseEntity.ok(Map.of("message", "Admin self-attendance workplace assigned.", "location", loc.getName()));
    }

    // --- Attendance Management & Audit ---
    @GetMapping("/attendance")
    public ResponseEntity<List<AttendanceRecordDto>> listAttendance(
            @RequestParam(required = false) LocalDate startDate,
            @RequestParam(required = false) LocalDate endDate,
            @RequestParam(required = false) String employeeCode,
            @RequestParam(required = false) String department,
            @RequestParam(required = false) String status,
            Authentication auth) {
        AuthPrincipal admin = requireAdmin(auth);
        return ResponseEntity.ok(adminService.listAttendance(admin.tenantId(), startDate, endDate, employeeCode, department, status));
    }

    @PostMapping("/attendance/manual")
    public ResponseEntity<AttendanceRecordDto> manualAttendance(
            @Valid @RequestBody ManualAttendanceCorrectionRequest req,
            Authentication auth,
            HttpServletRequest httpReq) {
        AuthPrincipal admin = requireAdmin(auth);
        return ResponseEntity.ok(adminService.manualCorrection(admin.tenantId(), req, admin.subjectCode(), extractIp(httpReq)));
    }

    @GetMapping("/attendance/audit-logs")
    public ResponseEntity<?> auditLogs(
            @RequestParam(required = false) String subjectId,
            Authentication auth) {
        AuthPrincipal admin = requireAdmin(auth);
        return ResponseEntity.ok(adminService.listAuditLogs(admin.tenantId(), subjectId));
    }

    @GetMapping("/reports/export-csv")
    public ResponseEntity<byte[]> exportCsv(
            @RequestParam(required = false) LocalDate startDate,
            @RequestParam(required = false) LocalDate endDate,
            @RequestParam(required = false) String employeeCode,
            @RequestParam(required = false) String department,
            @RequestParam(required = false) String status,
            Authentication auth) {
        AuthPrincipal admin = requireAdmin(auth);
        LocalDate s = startDate != null ? startDate : LocalDate.now().withDayOfMonth(1);
        LocalDate e = endDate != null ? endDate : LocalDate.now();
        List<AttendanceRecordDto> rows = adminService.listAttendance(admin.tenantId(), s, e, employeeCode, department, status);
        StringBuilder sb = new StringBuilder();
        sb.append("Date,Employee ID,Employee Name,Department,Status,Source,GPS Verified,Distance (m),Check-In,Check-Out,Worked Minutes,Workplace,Admin Reason\n");
        for (AttendanceRecordDto r : rows) {
            sb.append(csv(r.attendanceDate())).append(',')
              .append(csv(r.subjectId())).append(',')
              .append(csv(r.employeeName())).append(',')
              .append(csv(r.department())).append(',')
              .append(csv(r.status())).append(',')
              .append(csv(r.source())).append(',')
              .append(csv(r.gpsVerified())).append(',')
              .append(csv(r.checkInDistanceMeters())).append(',')
              .append(csv(r.checkInTime())).append(',')
              .append(csv(r.checkOutTime())).append(',')
              .append(csv(r.totalWorkingMinutes())).append(',')
              .append(csv(r.workplaceName())).append(',')
              .append(csv(r.manualReason())).append('\n');
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"otms_gps_attendance_" + s + "_to_" + e + ".csv\"")
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .body(sb.toString().getBytes(StandardCharsets.UTF_8));
    }

    // --- Admin Self Attendance (MY ATTENDANCE) ---
    @GetMapping("/self-attendance/status")
    public ResponseEntity<?> adminSelfStatus(Authentication auth) {
        AuthPrincipal admin = requireAdmin(auth);
        String tid = admin.tenantId();
        WorkplaceLocationDto assigned = adminService.getAssignedWorkplace(tid, "ADMIN", admin.subjectCode());
        AttendanceRecordDto today = attendanceEngineService
                .getTodayForSubject(tid, "ADMIN", admin.subjectCode(), admin.fullName(), "Administration")
                .orElse(null);
        List<AttendanceRecordDto> history = attendanceEngineService
                .getHistoryForSubject(tid, "ADMIN", admin.subjectCode(), admin.fullName(), "Administration", null, null);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("tenantId", tid);
        body.put("adminUsername", admin.subjectCode());
        body.put("adminName", admin.fullName());
        body.put("assignedWorkplace", assigned);
        body.put("today", today);
        body.put("history", history);
        return ResponseEntity.ok(body);
    }

    @PostMapping("/self-attendance/check-in")
    public ResponseEntity<?> adminSelfCheckIn(
            @Valid @RequestBody GpsAttendanceRequest req,
            Authentication auth,
            HttpServletRequest httpReq) {
        AuthPrincipal admin = requireAdmin(auth);
        return ResponseEntity.ok(attendanceEngineService.gpsCheckIn(
                admin.tenantId(), "ADMIN", admin.subjectCode(), admin.externalId(), null, admin.fullName(), req, extractIp(httpReq)));
    }

    @PostMapping("/self-attendance/check-out")
    public ResponseEntity<?> adminSelfCheckOut(
            @Valid @RequestBody GpsAttendanceRequest req,
            Authentication auth,
            HttpServletRequest httpReq) {
        AuthPrincipal admin = requireAdmin(auth);
        return ResponseEntity.ok(attendanceEngineService.gpsCheckOut(
                admin.tenantId(), "ADMIN", admin.subjectCode(), null, admin.fullName(), req, extractIp(httpReq)));
    }

    // --- Leave Management ---
    @GetMapping("/leaves")
    public ResponseEntity<List<LeaveApplicationDto>> listLeaves(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String search,
            Authentication auth) {
        AuthPrincipal admin = requireAdmin(auth);
        return ResponseEntity.ok(leaveService.getAllLeavesForAdmin(admin.tenantId(), status, search));
    }

    @PostMapping("/leaves/{id}/review")
    public ResponseEntity<LeaveApplicationDto> reviewLeave(
            @PathVariable Long id,
            @Valid @RequestBody LeaveReviewRequest req,
            Authentication auth) {
        AuthPrincipal admin = requireAdmin(auth);
        return ResponseEntity.ok(leaveService.reviewLeave(admin.tenantId(), id, req, admin.subjectCode()));
    }

    @GetMapping("/leaves/{id}/document")
    public ResponseEntity<byte[]> downloadLeaveDocument(@PathVariable Long id, Authentication auth) {
        AuthPrincipal admin = requireAdmin(auth);
        LeaveApplication app = leaveService.getLeaveEntityForDocument(admin.tenantId(), id);
        if (app.getDocumentData() == null || app.getDocumentData().length == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "No document attached.");
        }
        String ct = app.getDocumentContentType() != null ? app.getDocumentContentType() : MediaType.APPLICATION_OCTET_STREAM_VALUE;
        String name = app.getDocumentName() != null ? app.getDocumentName() : "document";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + name + "\"")
                .contentType(MediaType.parseMediaType(ct))
                .body(app.getDocumentData());
    }

    // --- Notifications ---
    @GetMapping("/notifications")
    public ResponseEntity<?> listAdminNotifications(Authentication auth) {
        AuthPrincipal admin = requireAdmin(auth);
        String tid = admin.tenantId();
        return ResponseEntity.ok(Map.of(
                "unreadCount", notificationService.countAdminUnread(tid),
                "notifications", notificationService.getAdminNotifications(tid)
        ));
    }

    @PatchMapping("/notifications/{id}/read")
    public ResponseEntity<?> markAdminNotificationRead(@PathVariable Long id, Authentication auth) {
        AuthPrincipal admin = requireAdmin(auth);
        return ResponseEntity.ok(notificationService.markAdminNotificationRead(admin.tenantId(), id));
    }

    @PostMapping("/notifications/read-all")
    public ResponseEntity<?> markAllAdminRead(Authentication auth) {
        AuthPrincipal admin = requireAdmin(auth);
        notificationService.markAllAdminRead(admin.tenantId());
        return ResponseEntity.ok(Map.of("message", "All notifications marked as read."));
    }

    @GetMapping("/notifications/delivery-logs")
    public ResponseEntity<?> listDeliveryLogs(Authentication auth) {
        AuthPrincipal admin = requireAdmin(auth);
        return ResponseEntity.ok(reminderLogRepository.findTop100ByTenantIdOrderBySentAtDesc(admin.tenantId()));
    }

    @GetMapping(value = "/notifications/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamAdminNotifications(Authentication auth) {
        AuthPrincipal admin = requireAdmin(auth);
        return notificationService.subscribeAdmin(admin.tenantId());
    }

    @PostMapping("/announcements")
    public ResponseEntity<?> broadcastAnnouncement(
            @Valid @RequestBody AnnouncementRequest req,
            Authentication auth) {
        AuthPrincipal admin = requireAdmin(auth);
        notificationService.notifyAllActiveEmployees(admin.tenantId(), req.title().trim(), req.description().trim(), "ANNOUNCEMENT");
        return ResponseEntity.ok(Map.of("message", "Announcement sent to active employees."));
    }

    private AuthPrincipal requireAdmin(Authentication auth) {
        if (auth == null || !(auth.getPrincipal() instanceof AuthPrincipal p) || !p.isAdmin()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Admin role required.");
        }
        return p;
    }

    private AuthPrincipal requireSuperAdmin(Authentication auth) {
        if (auth == null || !(auth.getPrincipal() instanceof AuthPrincipal p) || !p.isSuperAdmin()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Platform Owner access required.");
        }
        return p;
    }

    private String extractIp(HttpServletRequest req) {
        String fwd = req.getHeader("X-Forwarded-For");
        return (fwd != null && !fwd.isBlank()) ? fwd.split(",")[0].trim() : req.getRemoteAddr();
    }

    private String csv(Object val) {
        if (val == null) return "";
        String s = String.valueOf(val).replace("\"", "\"\"");
        if (s.contains(",") || s.contains("\"") || s.contains("\n")) return "\"" + s + "\"";
        return s;
    }
}
