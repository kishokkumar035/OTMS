package com.otms.attendance.controller;

import com.otms.attendance.dto.Dtos.*;
import com.otms.attendance.model.AdminRefreshSession;
import com.otms.attendance.model.CompanySettings;
import com.otms.attendance.model.Tenant;
import com.otms.attendance.model.User;
import com.otms.attendance.repository.*;
import com.otms.attendance.security.JwtAuthFilter.AuthPrincipal;
import com.otms.attendance.security.JwtService;
import com.otms.attendance.security.PasswordPolicy;
import com.otms.attendance.service.AdminOtpService;
import com.mongodb.client.MongoClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.*;

@RestController
@RequestMapping("/api")
public class AuthController {

    private static final int MAX_FAILED_ATTEMPTS = 5;
    private static final long LOCK_DURATION_SECONDS = 900; // 15 min
    private static final long REFRESH_TTL_SECONDS = 7 * 24 * 3600L;

    private final UserRepository userRepository;
    private final TenantRepository tenantRepository;
    private final CompanySettingsRepository settingsRepository;
    private final EmployeeRepository employeeRepository;
    private final AdminRefreshSessionRepository refreshSessionRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final MongoClient mongoClient;
    private final AdminOtpService adminOtpService;
    private final SecureRandom secureRandom = new SecureRandom();

    @Autowired
    public AuthController(
            UserRepository userRepository,
            TenantRepository tenantRepository,
            CompanySettingsRepository settingsRepository,
            EmployeeRepository employeeRepository,
            AdminRefreshSessionRepository refreshSessionRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            MongoClient mongoClient,
            AdminOtpService adminOtpService) {
        this.userRepository = userRepository;
        this.tenantRepository = tenantRepository;
        this.settingsRepository = settingsRepository;
        this.employeeRepository = employeeRepository;
        this.refreshSessionRepository = refreshSessionRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.mongoClient = mongoClient;
        this.adminOtpService = adminOtpService;
    }

    public AuthController(
            UserRepository userRepository,
            TenantRepository tenantRepository,
            CompanySettingsRepository settingsRepository,
            EmployeeRepository employeeRepository,
            AdminRefreshSessionRepository refreshSessionRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            MongoClient mongoClient) {
        this(userRepository, tenantRepository, settingsRepository, employeeRepository, refreshSessionRepository, passwordEncoder, jwtService, mongoClient, null);
    }

    /**
     * Public liveness endpoint — exposes ZERO database names, URIs, or internal infrastructure details.
     */
    @GetMapping("/health")
    public ResponseEntity<?> publicHealth() {
        return ResponseEntity.ok(Map.of("status", "UP"));
    }

    /**
     * Platform Owner / Super Admin ONLY infrastructure check.
     */
    @GetMapping("/platform/system-health")
    public ResponseEntity<?> platformSystemHealth(Authentication authentication) {
        AuthPrincipal p = requireSuperAdmin(authentication);
        if (p == null) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", "Platform Owner access required."));
        }
        try {
            mongoClient.getDatabase("admin").runCommand(new org.bson.Document("ping", 1));
            return ResponseEntity.ok(Map.of(
                    "status", "UP",
                    "dbStatus", "connected",
                    "tenantCount", tenantRepository.count(),
                    "adminUserCount", userRepository.count(),
                    "totalEmployeeCount", employeeRepository.count()
            ));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of(
                    "status", "DOWN",
                    "dbStatus", "disconnected"
            ));
        }
    }

    @GetMapping("/platform/tenants")
    public ResponseEntity<?> listTenants(Authentication authentication) {
        if (requireSuperAdmin(authentication) == null) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", "Platform Owner access required."));
        }
        List<Map<String, Object>> list = tenantRepository.findAllByOrderByCreatedAtDesc().stream().map(t -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", t.getId());
            m.put("tenantId", t.getTenantId());
            m.put("companyName", t.getCompanyName());
            m.put("industry", t.getIndustry());
            m.put("email", t.getEmail());
            m.put("phone", t.getPhone());
            m.put("plan", t.getPlan());
            m.put("status", t.getStatus());
            m.put("employeeCount", employeeRepository.countByTenantId(t.getTenantId()));
            m.put("adminCount", userRepository.countByTenantId(t.getTenantId()));
            m.put("createdAt", t.getCreatedAt());
            return m;
        }).toList();
        return ResponseEntity.ok(list);
    }

    @PatchMapping("/platform/tenants/{tenantId}/status")
    public ResponseEntity<?> updateTenantStatus(
            @PathVariable String tenantId,
            @RequestBody Map<String, String> body,
            Authentication authentication) {
        if (requireSuperAdmin(authentication) == null) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", "Platform Owner access required."));
        }
        String status = body.getOrDefault("status", "").trim().toUpperCase();
        if (!"ACTIVE".equals(status) && !"SUSPENDED".equals(status)) {
            return ResponseEntity.badRequest().body(Map.of("message", "Status must be ACTIVE or SUSPENDED."));
        }
        Tenant tenant = tenantRepository.findByTenantIdIgnoreCase(tenantId).orElse(null);
        if (tenant == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", "Tenant not found."));
        }
        tenant.setStatus(status);
        tenant.setUpdatedAt(Instant.now());
        return ResponseEntity.ok(tenantRepository.save(tenant));
    }

    @PostMapping("/auth/login")
    public ResponseEntity<?> login(@RequestBody LoginRequest request) {
        if (request.username() == null || request.password() == null || request.username().isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("message", "Username and password are required."));
        }
        String uname = request.username().trim();
        User user = userRepository.findByUsernameIgnoreCase(uname).orElse(null);
        if (user == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("message", "Invalid username or password."));
        }

        if (user.getLockedUntil() != null && user.getLockedUntil().isAfter(Instant.now())) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                    .body(Map.of("message", "Account temporarily locked due to repeated failed attempts. Try again later."));
        }

        if (!passwordEncoder.matches(request.password(), user.getPassword())) {
            int fails = user.getFailedLoginAttempts() + 1;
            user.setFailedLoginAttempts(fails);
            if (fails >= MAX_FAILED_ATTEMPTS) {
                user.setLockedUntil(Instant.now().plusSeconds(LOCK_DURATION_SECONDS));
            }
            userRepository.save(user);
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("message", "Invalid username or password."));
        }

        String tenantId = (user.getTenantId() != null && !user.getTenantId().isBlank()) ? user.getTenantId() : "TNT-DEFAULT";
        Tenant tenant = tenantRepository.findByTenantIdIgnoreCase(tenantId).orElse(null);
        if (tenant != null && !"ACTIVE".equalsIgnoreCase(tenant.getStatus())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("message", "Your company workspace is currently suspended. Contact platform support."));
        }

        user.setFailedLoginAttempts(0);
        user.setLockedUntil(null);
        userRepository.save(user);

        return ResponseEntity.ok(issueLoginTokens(user, tenant));
    }

    /**
     * Multi-Client / Company SaaS Self-Registration.
     * Creates a new isolated Tenant, CompanySettings, and Company Administrator account.
     */
    @PostMapping("/auth/register")
    public ResponseEntity<?> register(@RequestBody RegisterAdminRequest request) {
        if (request.companyName() == null || request.companyName().isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("message", "Company name is required."));
        }
        if (request.fullName() == null || request.fullName().isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("message", "Administrator full name is required."));
        }
        if (request.username() == null || request.username().isBlank() || request.username().trim().length() < 3) {
            return ResponseEntity.badRequest().body(Map.of("message", "Username must be at least 3 characters."));
        }
        String pwError = PasswordPolicy.validate(request.password());
        if (pwError != null) {
            return ResponseEntity.badRequest().body(Map.of("message", pwError));
        }

        String cleanUsername = request.username().trim().toLowerCase();
        if (userRepository.findByUsernameIgnoreCase(cleanUsername).isPresent()) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("message", "Username '" + cleanUsername + "' is already taken."));
        }

        String tenantId = generateUniqueTenantId();

        Tenant tenant = new Tenant();
        tenant.setTenantId(tenantId);
        tenant.setCompanyName(request.companyName().trim());
        tenant.setIndustry(request.industry() != null ? request.industry().trim() : "");
        tenant.setEmail(request.companyEmail() != null ? request.companyEmail().trim() : (request.email() != null ? request.email().trim() : ""));
        tenant.setPhone(request.companyPhone() != null ? request.companyPhone().trim() : (request.phone() != null ? request.phone().trim() : ""));
        tenant.setAddress(request.companyAddress() != null ? request.companyAddress().trim() : "");
        tenant.setPlan("STANDARD");
        tenant.setStatus("ACTIVE");
        tenantRepository.save(tenant);

        CompanySettings settings = new CompanySettings();
        settings.setId(tenantId);
        settings.setTenantId(tenantId);
        settings.setCompanyName(tenant.getCompanyName());
        settings.setCompanyTagline("Office Time Management System");
        settings.setAddress(tenant.getAddress());
        settings.setPhone(tenant.getPhone());
        settings.setEmail(tenant.getEmail());
        if (request.kioskPin() != null && !request.kioskPin().isBlank()) {
            settings.setKioskPinHash(passwordEncoder.encode(request.kioskPin().trim()));
        }
        settingsRepository.save(settings);

        User user = new User();
        user.setUsername(cleanUsername);
        user.setPassword(passwordEncoder.encode(request.password()));
        user.setFullName(request.fullName().trim());
        user.setEmail(request.email() != null ? request.email().trim() : "");
        user.setPhone(request.phone() != null ? request.phone().trim() : "");
        user.setDepartment(request.department() != null ? request.department().trim() : "Administration");
        user.setDesignation(request.designation() != null ? request.designation().trim() : "Company Administrator");
        user.setRole("admin");
        user.setTenantId(tenantId);
        userRepository.save(user);

        return ResponseEntity.status(HttpStatus.CREATED).body(issueLoginTokens(user, tenant));
    }

    @PostMapping("/auth/refresh")
    public ResponseEntity<?> refresh(@RequestBody RefreshRequest req) {
        if (req.refreshToken() == null || req.refreshToken().isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("message", "Refresh token is required."));
        }
        AdminRefreshSession session = refreshSessionRepository.findByTokenHash(sha256(req.refreshToken())).orElse(null);
        if (session == null || session.isRevoked() || session.getExpiresAt().isBefore(Instant.now())) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("message", "Session expired. Please log in again."));
        }
        User user = userRepository.findById(session.getUserId()).orElse(null);
        if (user == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("message", "User not found."));
        }
        Tenant tenant = tenantRepository.findByTenantIdIgnoreCase(session.getTenantId()).orElse(null);
        if (tenant != null && !"ACTIVE".equalsIgnoreCase(tenant.getStatus())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", "Company workspace suspended."));
        }
        String accessToken = jwtService.generateToken(user.getId(), user.getUsername(), user.getFullName(), user.getRole(), session.getTenantId());
        String companyName = tenant != null ? tenant.getCompanyName() : "OTMS";
        return ResponseEntity.ok(new LoginResponse(
                accessToken,
                req.refreshToken(),
                new UserProfile(user.getId(), user.getUsername(), user.getFullName(), user.getRole(), session.getTenantId(), companyName)
        ));
    }

    @PostMapping("/auth/logout")
    public ResponseEntity<?> logout(@RequestBody(required = false) Map<String, String> body, Authentication authentication) {
        if (body != null && body.get("refreshToken") != null && !body.get("refreshToken").isBlank()) {
            refreshSessionRepository.findByTokenHash(sha256(body.get("refreshToken"))).ifPresent(s -> {
                s.setRevoked(true);
                refreshSessionRepository.save(s);
            });
        } else if (authentication != null && authentication.getPrincipal() instanceof AuthPrincipal p) {
            var sessions = refreshSessionRepository.findByUserIdAndRevokedFalse(p.userId());
            sessions.forEach(s -> s.setRevoked(true));
            refreshSessionRepository.saveAll(sessions);
        }
        return ResponseEntity.ok(Map.of("message", "Logged out successfully."));
    }

    @GetMapping("/auth/me")
    public ResponseEntity<?> me(Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof AuthPrincipal p)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        Tenant tenant = tenantRepository.findByTenantIdIgnoreCase(p.tenantId()).orElse(null);
        return ResponseEntity.ok(new UserProfile(
                p.userId(), p.username(), p.fullName(), p.role(), p.tenantId(),
                tenant != null ? tenant.getCompanyName() : "OTMS"
        ));
    }

    @PostMapping("/auth/forgot-password/request-otp")
    public ResponseEntity<?> requestForgotPasswordOtp(@RequestBody AdminForgotOtpRequest req) {
        if (adminOtpService == null || req.identifier() == null || req.identifier().isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("message", "Username or registered email is required."));
        }
        User user = resolveAdminUserByIdentifier(req.identifier());
        if (user == null) {
            return ResponseEntity.ok(Map.of(
                    "otpSent", false,
                    "message", "If an active admin account matches your input, a 6-digit OTP has been sent."
            ));
        }
        try {
            return ResponseEntity.ok(adminOtpService.issueOtp(user, AdminOtpService.PURPOSE_FORGOT));
        } catch (org.springframework.web.server.ResponseStatusException ex) {
            return ResponseEntity.status(ex.getStatusCode()).body(Map.of("message", ex.getReason() != null ? ex.getReason() : "OTP error"));
        }
    }

    @PostMapping("/auth/forgot-password/verify-otp")
    public ResponseEntity<?> verifyForgotPasswordOtp(@RequestBody AdminVerifyOtpRequest req) {
        if (adminOtpService == null || req.identifier() == null || req.otp() == null) {
            return ResponseEntity.badRequest().body(Map.of("message", "Identifier and OTP are required."));
        }
        User user = resolveAdminUserByIdentifier(req.identifier());
        if (user == null) {
            return ResponseEntity.badRequest().body(Map.of("message", "Invalid account or OTP."));
        }
        try {
            String vt = adminOtpService.verifyOtp(user, AdminOtpService.PURPOSE_FORGOT, req.otp());
            return ResponseEntity.ok(Map.of("verified", true, "verificationToken", vt));
        } catch (org.springframework.web.server.ResponseStatusException ex) {
            return ResponseEntity.status(ex.getStatusCode()).body(Map.of("message", ex.getReason() != null ? ex.getReason() : "Invalid OTP"));
        }
    }

    @PostMapping("/auth/forgot-password/reset")
    public ResponseEntity<?> resetForgotPassword(@RequestBody AdminResetPasswordOtpRequest req) {
        if (adminOtpService == null || req.identifier() == null || req.newPassword() == null) {
            return ResponseEntity.badRequest().body(Map.of("message", "Missing required fields."));
        }
        String pwError = PasswordPolicy.validate(req.newPassword());
        if (pwError != null) {
            return ResponseEntity.badRequest().body(Map.of("message", pwError));
        }
        User user = resolveAdminUserByIdentifier(req.identifier());
        if (user == null) {
            return ResponseEntity.badRequest().body(Map.of("message", "Invalid account."));
        }
        try {
            adminOtpService.consumeVerifiedOtpOrCode(user, AdminOtpService.PURPOSE_FORGOT, req.verificationToken(), req.otp());
        } catch (org.springframework.web.server.ResponseStatusException ex) {
            return ResponseEntity.status(ex.getStatusCode()).body(Map.of("message", ex.getReason() != null ? ex.getReason() : "OTP error"));
        }
        user.setPassword(passwordEncoder.encode(req.newPassword()));
        user.setFailedLoginAttempts(0);
        user.setLockedUntil(null);
        userRepository.save(user);

        var sessions = refreshSessionRepository.findByUserIdAndRevokedFalse(user.getId());
        sessions.forEach(s -> s.setRevoked(true));
        refreshSessionRepository.saveAll(sessions);

        return ResponseEntity.ok(Map.of("message", "Admin password reset successfully. Please sign in with your new password."));
    }

    @PostMapping("/auth/change-password/request-otp")
    public ResponseEntity<?> requestChangePasswordOtp(Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof AuthPrincipal p)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        User user = userRepository.findById(p.userId()).orElse(null);
        if (user == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", "User not found."));
        }
        if (adminOtpService == null) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of("message", "OTP service unavailable."));
        }
        try {
            return ResponseEntity.ok(adminOtpService.issueOtp(user, AdminOtpService.PURPOSE_CHANGE));
        } catch (org.springframework.web.server.ResponseStatusException ex) {
            return ResponseEntity.status(ex.getStatusCode()).body(Map.of("message", ex.getReason() != null ? ex.getReason() : "OTP error"));
        }
    }

    @PostMapping("/auth/change-password/verify-otp")
    public ResponseEntity<?> verifyChangePasswordOtp(@RequestBody AdminVerifyOtpRequest req, Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof AuthPrincipal p)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        User user = userRepository.findById(p.userId()).orElse(null);
        if (user == null || adminOtpService == null) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("message", "Invalid request."));
        }
        try {
            String vt = adminOtpService.verifyOtp(user, AdminOtpService.PURPOSE_CHANGE, req.otp());
            return ResponseEntity.ok(Map.of("verified", true, "verificationToken", vt));
        } catch (org.springframework.web.server.ResponseStatusException ex) {
            return ResponseEntity.status(ex.getStatusCode()).body(Map.of("message", ex.getReason() != null ? ex.getReason() : "OTP error"));
        }
    }

    @PostMapping("/auth/change-password")
    public ResponseEntity<?> changePassword(@RequestBody ChangePasswordRequest request, Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof AuthPrincipal p)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        if (request.currentPassword() == null || request.newPassword() == null
                || request.currentPassword().isBlank() || request.newPassword().isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("message", "Both current and new passwords are required."));
        }
        String pwError = PasswordPolicy.validate(request.newPassword());
        if (pwError != null) {
            return ResponseEntity.badRequest().body(Map.of("message", pwError));
        }
        User user = userRepository.findById(p.userId()).orElse(null);
        if (user == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", "User not found."));
        }
        if (!passwordEncoder.matches(request.currentPassword(), user.getPassword())) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("message", "Current password is incorrect."));
        }
        if (adminOtpService != null && adminOtpService.isEmailOtpRequiredForChange(p.tenantId())) {
            try {
                adminOtpService.consumeVerifiedOtpOrCode(user, AdminOtpService.PURPOSE_CHANGE, request.verificationToken(), request.otp());
            } catch (org.springframework.web.server.ResponseStatusException ex) {
                return ResponseEntity.status(ex.getStatusCode()).body(Map.of("message", ex.getReason() != null ? ex.getReason() : "Email OTP verification is required."));
            }
        }
        user.setPassword(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);
        var sessions = refreshSessionRepository.findByUserIdAndRevokedFalse(user.getId());
        sessions.forEach(s -> s.setRevoked(true));
        refreshSessionRepository.saveAll(sessions);
        return ResponseEntity.ok(Map.of("message", "Password changed successfully."));
    }

    private User resolveAdminUserByIdentifier(String identifier) {
        String trimmed = identifier.trim();
        Optional<User> byUsername = userRepository.findByUsernameIgnoreCase(trimmed);
        if (byUsername.isPresent()) return byUsername.get();
        if (trimmed.contains("@")) {
            List<User> byEmail = userRepository.findAllByEmailIgnoreCase(trimmed);
            if (byEmail.size() == 1) return byEmail.get(0);
        }
        return null;
    }

    private LoginResponse issueLoginTokens(User user, Tenant tenant) {
        String tenantId = (user.getTenantId() != null && !user.getTenantId().isBlank()) ? user.getTenantId() : "TNT-DEFAULT";
        String token = jwtService.generateToken(user.getId(), user.getUsername(), user.getFullName(), user.getRole(), tenantId);
        String rawRefresh = generateSecureToken();
        AdminRefreshSession session = new AdminRefreshSession();
        session.setTokenHash(sha256(rawRefresh));
        session.setUserId(user.getId());
        session.setTenantId(tenantId);
        session.setExpiresAt(Instant.now().plusSeconds(REFRESH_TTL_SECONDS));
        refreshSessionRepository.save(session);

        String companyName = tenant != null ? tenant.getCompanyName() : "OTMS";
        UserProfile profile = new UserProfile(user.getId(), user.getUsername(), user.getFullName(), user.getRole(), tenantId, companyName);
        return new LoginResponse(token, rawRefresh, profile);
    }

    private AuthPrincipal requireSuperAdmin(Authentication authentication) {
        if (authentication != null && authentication.getPrincipal() instanceof AuthPrincipal p && p.isSuperAdmin()) {
            return p;
        }
        return null;
    }

    private String generateUniqueTenantId() {
        String code;
        do {
            int n = 100000 + secureRandom.nextInt(900000);
            code = "TNT-" + n;
        } while (tenantRepository.existsByTenantIdIgnoreCase(code));
        return code;
    }

    private String generateSecureToken() {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String sha256(String value) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
