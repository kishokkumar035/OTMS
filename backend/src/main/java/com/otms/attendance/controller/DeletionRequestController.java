package com.otms.attendance.controller;

import com.otms.attendance.model.*;
import com.otms.attendance.model.DeletionRequest.Status;
import com.otms.attendance.model.DeletionRequest.Type;
import com.otms.attendance.repository.*;
import com.otms.attendance.security.JwtAuthFilter.AuthPrincipal;
import com.mongodb.client.MongoClient;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.*;

@RestController
@RequestMapping("/api/platform")
public class DeletionRequestController {

    private final DeletionRequestRepository deletionRepo;
    private final UserRepository            userRepo;
    private final TenantRepository          tenantRepo;
    private final EmployeeRepository        employeeRepo;
    private final AttendanceRepository      attendanceRepo;
    private final CompanySettingsRepository settingsRepo;
    private final AdminRefreshSessionRepository refreshRepo;
    private final MongoClient               mongoClient;

    public DeletionRequestController(
            DeletionRequestRepository deletionRepo,
            UserRepository userRepo,
            TenantRepository tenantRepo,
            EmployeeRepository employeeRepo,
            AttendanceRepository attendanceRepo,
            CompanySettingsRepository settingsRepo,
            AdminRefreshSessionRepository refreshRepo,
            MongoClient mongoClient) {
        this.deletionRepo  = deletionRepo;
        this.userRepo      = userRepo;
        this.tenantRepo    = tenantRepo;
        this.employeeRepo  = employeeRepo;
        this.attendanceRepo = attendanceRepo;
        this.settingsRepo  = settingsRepo;
        this.refreshRepo   = refreshRepo;
        this.mongoClient   = mongoClient;
    }

    // ── Admin: submit a delete or deactivate request ──────────────
    @PostMapping("/deletion-requests")
    public ResponseEntity<?> submitRequest(
            @RequestBody Map<String, String> body,
            Authentication auth) {

        AuthPrincipal p = principal(auth);
        if (p == null) return unauthorized();

        String typeStr = body.getOrDefault("type", "ACCOUNT_DELETE").toUpperCase();
        Type type;
        try { type = Type.valueOf(typeStr); }
        catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", "type must be ACCOUNT_DELETE or ACCOUNT_DEACTIVATE"));
        }

        String reason = body.getOrDefault("reason", "").trim();
        if (reason.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("message", "A reason is required."));
        }

        // Block if there's already a pending request from this user
        if (deletionRepo.existsByRequestingUserIdAndStatus(p.userId(), Status.PENDING)) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("message", "You already have a pending request. Wait for the Platform Owner to review it."));
        }

        Tenant tenant = tenantRepo.findByTenantIdIgnoreCase(p.tenantId()).orElse(null);
        String companyName = tenant != null ? tenant.getCompanyName() : p.tenantId();

        DeletionRequest req = new DeletionRequest();
        req.setRequestingUserId(p.userId());
        req.setRequestingUsername(p.username());
        req.setRequestingFullName(p.fullName());
        req.setTenantId(p.tenantId());
        req.setCompanyName(companyName);
        req.setType(type);
        req.setReason(reason);

        return ResponseEntity.status(HttpStatus.CREATED).body(deletionRepo.save(req));
    }

    // ── Admin: view own requests ───────────────────────────────────
    @GetMapping("/deletion-requests/mine")
    public ResponseEntity<?> myRequests(Authentication auth) {
        AuthPrincipal p = principal(auth);
        if (p == null) return unauthorized();
        return ResponseEntity.ok(deletionRepo.findByTenantIdOrderByCreatedAtDesc(p.tenantId()));
    }

    // ── Platform Owner: list all requests ─────────────────────────
    @GetMapping("/deletion-requests")
    public ResponseEntity<?> listAll(
            @RequestParam(required = false) String status,
            Authentication auth) {

        if (!isSuperAdmin(auth)) return forbidden();

        List<DeletionRequest> list;
        if (status != null && !status.isBlank()) {
            try { list = deletionRepo.findByStatusOrderByCreatedAtDesc(Status.valueOf(status.toUpperCase())); }
            catch (IllegalArgumentException e) { list = deletionRepo.findAllByOrderByCreatedAtDesc(); }
        } else {
            list = deletionRepo.findAllByOrderByCreatedAtDesc();
        }
        return ResponseEntity.ok(list);
    }

    // ── Platform Owner: pending count (for notification badge) ────
    @GetMapping("/deletion-requests/pending-count")
    public ResponseEntity<?> pendingCount(Authentication auth) {
        if (!isSuperAdmin(auth)) return forbidden();
        return ResponseEntity.ok(Map.of("count", deletionRepo.countByStatus(Status.PENDING)));
    }

    // ── Platform Owner: approve or reject ─────────────────────────
    @PostMapping("/deletion-requests/{id}/review")
    public ResponseEntity<?> review(
            @PathVariable String id,
            @RequestBody Map<String, String> body,
            Authentication auth) {

        AuthPrincipal p = principalSuperAdmin(auth);
        if (p == null) return forbidden();

        DeletionRequest req = deletionRepo.findById(id).orElse(null);
        if (req == null) return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", "Request not found."));
        if (req.getStatus() != Status.PENDING) {
            return ResponseEntity.badRequest().body(Map.of("message", "Request has already been reviewed."));
        }

        String decision = body.getOrDefault("decision", "").toUpperCase();
        if (!"APPROVE".equals(decision) && !"REJECT".equals(decision)) {
            return ResponseEntity.badRequest().body(Map.of("message", "decision must be APPROVE or REJECT"));
        }

        req.setReviewNote(body.getOrDefault("reviewNote", ""));
        req.setReviewedByUserId(p.userId());
        req.setReviewedByUsername(p.username());
        req.setReviewedAt(Instant.now());

        if ("REJECT".equals(decision)) {
            req.setStatus(Status.REJECTED);
            deletionRepo.save(req);
            return ResponseEntity.ok(Map.of("message", "Request rejected.", "request", req));
        }

        // ── APPROVE: execute the action ───────────────────────────
        req.setStatus(Status.APPROVED);
        deletionRepo.save(req);

        String tenantId = req.getTenantId();
        boolean isDefaultTenant = "TNT-DEFAULT".equalsIgnoreCase(tenantId);

        if (req.getType() == Type.ACCOUNT_DEACTIVATE) {
            // Suspend tenant
            tenantRepo.findByTenantIdIgnoreCase(tenantId).ifPresent(t -> {
                t.setStatus("SUSPENDED");
                t.setUpdatedAt(Instant.now());
                tenantRepo.save(t);
            });
            // Revoke all admin sessions for this tenant
            userRepo.findByTenantId(tenantId).forEach(u -> {
                refreshRepo.findByUserIdAndRevokedFalse(u.getId()).forEach(s -> {
                    s.setRevoked(true);
                    refreshRepo.save(s);
                });
            });
            return ResponseEntity.ok(Map.of("message", "Tenant suspended and all sessions revoked.", "request", req));
        }

        // ACCOUNT_DELETE — wipe everything for this tenant (protect TNT-DEFAULT super_admin)
        if (isDefaultTenant) {
            // Only remove non-super_admin users
            userRepo.findByTenantId(tenantId).stream()
                    .filter(u -> !"super_admin".equalsIgnoreCase(u.getRole()))
                    .forEach(u -> {
                        refreshRepo.findByUserIdAndRevokedFalse(u.getId()).forEach(s -> { s.setRevoked(true); refreshRepo.save(s); });
                        userRepo.delete(u);
                    });
        } else {
            userRepo.findByTenantId(tenantId).forEach(u -> {
                refreshRepo.findByUserIdAndRevokedFalse(u.getId()).forEach(s -> { s.setRevoked(true); refreshRepo.save(s); });
                userRepo.delete(u);
            });
            employeeRepo.deleteByTenantId(tenantId);
            settingsRepo.deleteByTenantId(tenantId);
            tenantRepo.findByTenantIdIgnoreCase(tenantId).ifPresent(tenantRepo::delete);
        }

        return ResponseEntity.ok(Map.of("message", "Tenant workspace fully deleted.", "request", req));
    }

    // ── Platform Owner: directly delete a specific user ───────────
    @DeleteMapping("/users/{userId}")
    public ResponseEntity<?> deleteUser(@PathVariable String userId, Authentication auth) {
        if (!isSuperAdmin(auth)) return forbidden();

        User u = userRepo.findById(userId).orElse(null);
        if (u == null) return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", "User not found."));
        if ("super_admin".equalsIgnoreCase(u.getRole())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", "Cannot delete the Platform Owner account."));
        }
        refreshRepo.findByUserIdAndRevokedFalse(u.getId()).forEach(s -> { s.setRevoked(true); refreshRepo.save(s); });
        userRepo.delete(u);
        return ResponseEntity.ok(Map.of("message", "User '" + u.getUsername() + "' deleted."));
    }

    // ── Platform Owner: list all admin users ──────────────────────
    @GetMapping("/users")
    public ResponseEntity<?> listUsers(Authentication auth) {
        if (!isSuperAdmin(auth)) return forbidden();
        List<Map<String, Object>> result = userRepo.findAll().stream()
                .filter(u -> !"super_admin".equalsIgnoreCase(u.getRole()))
                .map(u -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", u.getId());
                    m.put("username", u.getUsername());
                    m.put("fullName", u.getFullName());
                    m.put("role", u.getRole());
                    m.put("tenantId", u.getTenantId());
                    m.put("email", u.getEmail());
                    m.put("createdAt", u.getCreatedAt());
                    return m;
                }).toList();
        return ResponseEntity.ok(result);
    }

    // ── Platform Owner: detailed database health ──────────────────
    @GetMapping("/db-health")
    public ResponseEntity<?> dbHealth(Authentication auth) {
        if (!isSuperAdmin(auth)) return forbidden();

        Map<String, Object> result = new LinkedHashMap<>();

        // MongoDB
        Map<String, Object> mongo = new LinkedHashMap<>();
        try {
            mongoClient.getDatabase("admin").runCommand(new org.bson.Document("ping", 1));
            var dbNames = new ArrayList<String>();
            mongoClient.listDatabaseNames().forEach(dbNames::add);

            var db = mongoClient.getDatabase("otms_attendance");
            var stats = db.runCommand(new org.bson.Document("dbStats", 1));

            mongo.put("status", "CONNECTED");
            mongo.put("type", "MongoDB");
            mongo.put("host", "localhost:27017");
            mongo.put("database", "otms_attendance");
            mongo.put("collections", db.listCollectionNames().into(new ArrayList<>()));
            mongo.put("dataSize", stats.get("dataSize"));
            mongo.put("storageSize", stats.get("storageSize"));
            mongo.put("objects", stats.get("objects"));
            mongo.put("tenantCount", tenantRepo.count());
            mongo.put("userCount", userRepo.count());
            mongo.put("employeeCount", employeeRepo.count());
        } catch (Exception e) {
            mongo.put("status", "DISCONNECTED");
            mongo.put("type", "MongoDB");
            mongo.put("host", "localhost:27017");
            mongo.put("database", "otms_attendance");
            mongo.put("error", e.getMessage());
        }
        result.put("coreDatabase", mongo);

        return ResponseEntity.ok(result);
    }

    // ── helpers ───────────────────────────────────────────────────
    private AuthPrincipal principal(Authentication auth) {
        if (auth != null && auth.getPrincipal() instanceof AuthPrincipal p) return p;
        return null;
    }
    private AuthPrincipal principalSuperAdmin(Authentication auth) {
        AuthPrincipal p = principal(auth);
        return (p != null && p.isSuperAdmin()) ? p : null;
    }
    private boolean isSuperAdmin(Authentication auth) {
        return principalSuperAdmin(auth) != null;
    }
    private ResponseEntity<?> unauthorized() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("message", "Authentication required."));
    }
    private ResponseEntity<?> forbidden() {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", "Platform Owner access required."));
    }
}
