package com.otms.employeeportal.adminintegration;

import com.otms.employeeportal.attendance.AttendanceEngineService;
import com.otms.employeeportal.attendance.PortalAttendanceRecord;
import com.otms.employeeportal.attendance.PortalAttendanceRepository;
import com.otms.employeeportal.authentication.EmployeeAccount;
import com.otms.employeeportal.authentication.EmployeeAccountRepository;
import com.otms.employeeportal.database.OtmsExistingDbService;
import com.otms.employeeportal.security.JwtAuthFilter.AuthPrincipal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;

/**
 * Attendance Synchronization Bridge
 *
 * Purpose: When admin saves attendance through the core-backend Attendance Table
 * (POST /api/attendance/bulk → MongoDB), those records must also appear in the
 * employee-backend PostgreSQL attendance_records table so that Attendance Management
 * page, Employee Portal and Android App all show the same data.
 *
 * This controller accepts the core-backend attendance format and upserts to PostgreSQL.
 *
 * Employee ID mapping:
 *   Core backend:     AttendanceRecord.employeeId  = MongoDB Employee._id (ObjectId string)
 *   Employee backend: PortalAttendanceRecord.subjectId = EmployeeAccount.employeeCode ("EMP-00001")
 *
 * The bridge resolves MongoDB Employee._id → EmployeeAccount.externalEmployeeId → employeeCode.
 */
@RestController
@RequestMapping("/api/admin/emp-mgmt/attendance")
public class AttendanceSyncController {

    private static final Logger log = LoggerFactory.getLogger(AttendanceSyncController.class);
    private static final DateTimeFormatter HM_FMT  = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter HMS_FMT  = DateTimeFormatter.ofPattern("HH:mm:ss");

    @Value("${otms.internal.sync-secret:otms-internal-sync-key}")
    private String syncSecret;

    private final PortalAttendanceRepository attendanceRepo;
    private final EmployeeAccountRepository accountRepo;
    private final AttendanceEngineService engineService;

    public AttendanceSyncController(
            PortalAttendanceRepository attendanceRepo,
            EmployeeAccountRepository accountRepo,
            AttendanceEngineService engineService) {
        this.attendanceRepo  = attendanceRepo;
        this.accountRepo     = accountRepo;
        this.engineService   = engineService;
    }

    // ─────────────────────────────────────────────────────────────────────────
    // POST /api/admin/emp-mgmt/attendance/sync-core
    //
    // Accepts the bulk attendance format produced by the core backend:
    //   {
    //     "date": "2024-12-03",
    //     "tenantId": "TNT-DEFAULT",
    //     "items": [
    //       {
    //         "employeeId":  "674abc123def...",   ← MongoDB Employee._id
    //         "empCode":     "EMP-00001",          ← derived from employeeNumber
    //         "status":      "present",
    //         "remarks":     "",
    //         "checkInTime": "09:30"               ← optional HH:mm or HH:mm:ss
    //       }
    //     ]
    //   }
    //
    // For each item:
    //   1. Resolve employeeCode from externalEmployeeId OR empCode
    //   2. Find PortalAttendanceRecord for (tenantId, subjectId, date)
    //   3. Upsert: status, source=ADMIN_TABLE, manual reason from remarks
    //   4. Set checkInTime as Instant if provided and no existing GPS check-in
    //
    // Returns: { synced: N, skipped: N, errors: [...] }
    // ─────────────────────────────────────────────────────────────────────────
    @PostMapping("/sync-core")
    public ResponseEntity<?> syncFromCore(
            @RequestBody CoreSyncRequest req,
            @RequestHeader(value = "X-Sync-Secret", required = false) String secret,
            Authentication auth) {

        // Allow either an authenticated admin JWT or the internal sync secret
        boolean hasAdminJwt = false;
        if (auth != null && auth.isAuthenticated() && auth.getPrincipal() instanceof AuthPrincipal ap) {
            hasAdminJwt = ap.isAdmin();
        }
        boolean hasValidSecret = syncSecret != null && syncSecret.equals(secret);
        if (!hasAdminJwt && !hasValidSecret) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "Unauthorized sync request"));
        }

        String tenantId = OtmsExistingDbService.normalizeTenant(
                req.tenantId() != null ? req.tenantId() : resolveTenant(auth));

        if (req.date() == null || req.date().isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "date is required"));
        }

        LocalDate date;
        try {
            date = LocalDate.parse(req.date().trim());
        } catch (DateTimeParseException e) {
            return ResponseEntity.badRequest().body(Map.of("error", "Invalid date format: " + req.date()));
        }

        List<String> errors = new ArrayList<>();
        int synced = 0, skipped = 0;

        for (CoreSyncItem item : (req.items() == null ? List.<CoreSyncItem>of() : req.items())) {
            try {
                // ── 1. Resolve the portal employee code ───────────────────────
                String employeeCode = resolveEmployeeCode(tenantId, item);
                if (employeeCode == null) {
                    skipped++;
                    errors.add("No portal account for " +
                            (item.empCode() != null ? item.empCode() : item.employeeId()));
                    continue;
                }

                // ── 2. Upsert attendance record ───────────────────────────────
                PortalAttendanceRecord rec = attendanceRepo
                        .findByTenantIdAndSubjectTypeAndSubjectIdIgnoreCaseAndAttendanceDate(
                                tenantId, "EMPLOYEE", employeeCode, date)
                        .orElseGet(PortalAttendanceRecord::new);

                boolean isNew = (rec.getId() == null);

                // Do not overwrite a GPS-verified or QR check-in with an Admin Table entry
                // unless this is a new record (never had any check-in at all)
                boolean hasRealCheckIn = !isNew && rec.isGpsVerified();

                rec.setTenantId(tenantId);
                rec.setSubjectType("EMPLOYEE");
                rec.setSubjectId(employeeCode.toUpperCase());
                rec.setAttendanceDate(date);

                // Update status (always — admin table is authoritative for status)
                if (item.status() != null && !item.status().isBlank()) {
                    rec.setStatus(item.status().trim().toLowerCase());
                }

                // Set check-in time only if the record has no existing GPS check-in
                if (!hasRealCheckIn && item.checkInTime() != null && !item.checkInTime().isBlank()) {
                    Instant checkIn = parseTimeToInstant(item.checkInTime(), date, ZoneId.of("Asia/Kolkata"));
                    if (checkIn != null) {
                        rec.setCheckInTime(checkIn);
                    }
                }

                // Set remarks as manual reason
                if (item.remarks() != null && !item.remarks().isBlank()) {
                    rec.setManualReason(item.remarks().trim());
                }

                if (isNew) {
                    rec.setSource("ADMIN_TABLE");
                    rec.setVerificationStatus("ADMIN_TABLE");
                    rec.setGpsVerified(false);
                    rec.setCreatedAt(Instant.now());
                } else if (!"GPS".equals(rec.getSource()) && !"QR".equals(rec.getSource())) {
                    // Only update source for non-GPS/QR records
                    rec.setSource("ADMIN_TABLE");
                }

                rec.setModifiedByAdminId("ADMIN_TABLE_SYNC");
                rec.setModifiedAt(Instant.now());
                rec.setUpdatedAt(Instant.now());

                attendanceRepo.save(rec);
                synced++;

            } catch (Exception e) {
                log.warn("Sync error for item {}: {}", item, e.getMessage());
                errors.add("Error for " +
                        (item.empCode() != null ? item.empCode() : item.employeeId()) +
                        ": " + e.getMessage());
            }
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("synced", synced);
        result.put("skipped", skipped);
        result.put("date", date.toString());
        result.put("tenantId", tenantId);
        if (!errors.isEmpty()) result.put("errors", errors);
        return ResponseEntity.ok(result);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // GET /api/admin/emp-mgmt/attendance/today-enhanced?date=YYYY-MM-DD
    //
    // Returns today's (or any date's) attendance merged with employee-backend
    // data. Used by the core backend's attendance page to show check-in/check-out
    // times from portal/GPS alongside admin-entered statuses.
    //
    // Returns list of:
    //   { employeeMongoId, employeeCode, checkInTime, checkOutTime,
    //     status, source, gpsVerified, totalWorkingMinutes }
    // ─────────────────────────────────────────────────────────────────────────
    @GetMapping("/today-enhanced")
    public ResponseEntity<?> getTodayEnhanced(
            @RequestParam(required = false) String date,
            @RequestParam(required = false) String tenantId,
            @RequestHeader(value = "X-Sync-Secret", required = false) String secret,
            Authentication auth) {

        // Accept internal sync secret or admin JWT
        boolean hasAdminJwt = false;
        if (auth != null && auth.isAuthenticated() && auth.getPrincipal() instanceof AuthPrincipal ap) {
            hasAdminJwt = ap.isAdmin();
        }
        boolean hasValidSecret = syncSecret != null && syncSecret.equals(secret);
        if (!hasAdminJwt && !hasValidSecret) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "Unauthorized"));
        }

        // Resolve tenant: query param overrides JWT (needed for internal calls)
        String resolvedTenant;
        if (tenantId != null && !tenantId.isBlank()) {
            resolvedTenant = OtmsExistingDbService.normalizeTenant(tenantId);
        } else {
            resolvedTenant = resolveTenant(auth);
        }

        LocalDate targetDate = (date != null && !date.isBlank())
                ? LocalDate.parse(date.trim())
                : LocalDate.now();

        // All PostgreSQL attendance records for this tenant+date
        List<PortalAttendanceRecord> portalRecs = attendanceRepo
                .findByTenantIdAndSubjectTypeAndAttendanceDateBetweenOrderByAttendanceDateDescUpdatedAtDesc(
                        resolvedTenant, "EMPLOYEE", targetDate, targetDate);

        // Build a map: employeeCode (uppercase) → record
        Map<String, PortalAttendanceRecord> byCode = new LinkedHashMap<>();
        for (PortalAttendanceRecord r : portalRecs) {
            if (r.getSubjectId() != null) {
                byCode.put(r.getSubjectId().toUpperCase(), r);
            }
        }

        // Also build reverse map: portalEmployeeCode → externalEmployeeId (MongoDB _id)
        // so the frontend can correlate with its MongoDB employee list
        List<EmployeeAccount> accounts = accountRepo.findByTenantId(resolvedTenant);
        Map<String, String> codeToMongoId = new HashMap<>();
        for (EmployeeAccount acc : accounts) {
            if (acc.getEmployeeCode() != null && acc.getExternalEmployeeId() != null) {
                codeToMongoId.put(acc.getEmployeeCode().toUpperCase(), acc.getExternalEmployeeId());
            }
        }

        List<Map<String, Object>> result = new ArrayList<>();
        for (Map.Entry<String, PortalAttendanceRecord> entry : byCode.entrySet()) {
            PortalAttendanceRecord r = entry.getValue();
            String mongoId = codeToMongoId.get(entry.getKey());

            Map<String, Object> row = new LinkedHashMap<>();
            row.put("employeeCode",   entry.getKey());
            row.put("employeeMongoId", mongoId);    // may be null if no account mapping
            row.put("status",         r.getStatus());
            row.put("source",         r.getSource());
            row.put("gpsVerified",    r.isGpsVerified());
            row.put("checkInTime",    r.getCheckInTime());   // Instant or null
            row.put("checkOutTime",   r.getCheckOutTime());  // Instant or null
            row.put("totalWorkingMinutes", r.getTotalWorkingMinutes());
            row.put("verificationStatus",  r.getVerificationStatus());
            row.put("shiftName",      r.getShiftName());
            row.put("lateMinutes",    r.getLateMinutes());
            result.add(row);
        }

        return ResponseEntity.ok(Map.of(
                "date",    targetDate.toString(),
                "records", result,
                "count",   result.size()
        ));
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Helpers
    // ─────────────────────────────────────────────────────────────────────────

    private String resolveEmployeeCode(String tenantId, CoreSyncItem item) {
        // Strategy 1: externalEmployeeId (MongoDB _id) → EmployeeAccount
        if (item.employeeId() != null && !item.employeeId().isBlank()) {
            Optional<EmployeeAccount> acc = accountRepo.findByExternalEmployeeId(item.employeeId().trim());
            if (acc.isPresent() && tenantId.equalsIgnoreCase(acc.get().getTenantId())) {
                return acc.get().getEmployeeCode();
            }
        }

        // Strategy 2: empCode directly (e.g. "EMP-00001") → EmployeeAccount
        if (item.empCode() != null && !item.empCode().isBlank()) {
            Optional<EmployeeAccount> acc = accountRepo
                    .findByTenantIdAndEmployeeCodeIgnoreCase(tenantId, item.empCode().trim());
            if (acc.isPresent()) return acc.get().getEmployeeCode();
        }

        return null;  // no portal account for this employee
    }

    private Instant parseTimeToInstant(String timeStr, LocalDate date, ZoneId zone) {
        String cleaned = timeStr.trim();
        try {
            LocalTime lt = cleaned.length() == 5
                    ? LocalTime.parse(cleaned, HM_FMT)
                    : LocalTime.parse(cleaned, HMS_FMT);
            return ZonedDateTime.of(date, lt, zone).toInstant();
        } catch (DateTimeParseException ex) {
            return null;
        }
    }

    private String resolveTenant(Authentication auth) {
        if (auth != null && auth.getPrincipal() instanceof AuthPrincipal p
                && p.tenantId() != null && !p.tenantId().isBlank()) {
            return p.tenantId();
        }
        return "TNT-DEFAULT";
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Request / response records
    // ─────────────────────────────────────────────────────────────────────────

    public record CoreSyncRequest(
            String date,
            String tenantId,
            java.util.List<CoreSyncItem> items
    ) {}

    public record CoreSyncItem(
            String employeeId,   // MongoDB Employee._id
            String empCode,      // "EMP-00001" derived from employeeNumber
            String status,
            String remarks,
            String checkInTime   // "HH:mm" or "HH:mm:ss" optional
    ) {}
}
