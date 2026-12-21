package com.otms.employeeportal.authentication;

import com.otms.employeeportal.audit.AuditService;
import com.otms.employeeportal.common.Dtos.*;
import com.otms.employeeportal.config.AppProperties;
import com.otms.employeeportal.database.OtmsExistingDbService;
import com.otms.employeeportal.database.OtmsExistingDbService.ExistingEmployee;
import com.otms.employeeportal.employee.EmployeePreference;
import com.otms.employeeportal.employee.EmployeePreferenceRepository;
import com.otms.employeeportal.employee.EmployeeProfile;
import com.otms.employeeportal.employee.EmployeeProfileRepository;
import com.otms.employeeportal.exception.ApiException;
import com.otms.employeeportal.location.EmployeeWorkplaceAssignmentRepository;
import com.otms.employeeportal.location.WorkplaceLocation;
import com.otms.employeeportal.otp.OtpService;
import com.otms.employeeportal.security.JwtService;
import com.otms.employeeportal.settings.TenantSettingsService;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.*;

@Service
public class EmployeeAuthService {

    private static final int MAX_FAILED_ATTEMPTS = 5;
    private static final long LOCK_SECONDS = 900;

    private final EmployeeAccountRepository accountRepository;
    private final EmployeeSessionRepository sessionRepository;
    private final PasswordResetTokenRepository resetTokenRepository;
    private final EmployeeProfileRepository profileRepository;
    private final EmployeePreferenceRepository preferenceRepository;
    private final EmployeeWorkplaceAssignmentRepository assignmentRepository;
    private final OtmsExistingDbService existingDbService;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuditService auditService;
    private final OtpService otpService;
    private final TenantSettingsService tenantSettingsService;
    private final AppProperties properties;
    private final SecureRandom secureRandom = new SecureRandom();

    public EmployeeAuthService(
            EmployeeAccountRepository accountRepository,
            EmployeeSessionRepository sessionRepository,
            PasswordResetTokenRepository resetTokenRepository,
            EmployeeProfileRepository profileRepository,
            EmployeePreferenceRepository preferenceRepository,
            EmployeeWorkplaceAssignmentRepository assignmentRepository,
            OtmsExistingDbService existingDbService,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            AuditService auditService,
            OtpService otpService,
            TenantSettingsService tenantSettingsService,
            AppProperties properties) {
        this.accountRepository = accountRepository;
        this.sessionRepository = sessionRepository;
        this.resetTokenRepository = resetTokenRepository;
        this.profileRepository = profileRepository;
        this.preferenceRepository = preferenceRepository;
        this.assignmentRepository = assignmentRepository;
        this.existingDbService = existingDbService;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.auditService = auditService;
        this.otpService = otpService;
        this.tenantSettingsService = tenantSettingsService;
        this.properties = properties;
    }

    @Transactional(noRollbackFor = ApiException.class)
    public LoginResponse login(EmployeeLoginRequest req, String userAgent, String ipAddress) {
        EmployeeAccount account = resolveAccountByLoginId(req.tenantId(), req.employeeId())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Invalid Employee ID or password."));

        if (account.getLockedUntil() != null && account.getLockedUntil().isAfter(Instant.now())) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "ACCOUNT_LOCKED",
                    "Too many failed login attempts. Account is temporarily locked for 15 minutes.");
        }

        if (!"ACTIVE".equalsIgnoreCase(account.getAccountStatus())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_DEACTIVATED",
                    "Your employee portal account is deactivated. Please contact your administrator.");
        }

        if (!existingDbService.isTenantActive(account.getTenantId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "TENANT_SUSPENDED",
                    "Your organization workspace is currently suspended. Contact your administrator.");
        }

        Optional<ExistingEmployee> existingOpt = existingDbService.findByExternalId(account.getExternalEmployeeId());
        if (existingOpt.isPresent() && !"active".equalsIgnoreCase(existingOpt.get().status())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "EMPLOYEE_INACTIVE",
                    "Your employment status is currently " + existingOpt.get().status() + ". Access denied.");
        }

        if (!passwordEncoder.matches(req.password(), account.getPasswordHash())) {
            int fails = account.getFailedLoginAttempts() + 1;
            account.setFailedLoginAttempts(fails);
            if (fails >= MAX_FAILED_ATTEMPTS) {
                account.setLockedUntil(Instant.now().plusSeconds(LOCK_SECONDS));
            }
            account.setUpdatedAt(Instant.now());
            accountRepository.save(account);
            auditService.log(account.getTenantId(), null, "EMPLOYEE", account.getEmployeeCode(), null, "LOGIN_FAILED",
                    null, null, null, null, null, null, "Invalid password attempt",
                    account.getEmployeeCode(), "EMPLOYEE", null, null, null, null, ipAddress);
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Invalid Employee ID or password.");
        }

        account.setFailedLoginAttempts(0);
        account.setLockedUntil(null);
        account.setLastLoginAt(Instant.now());
        account.setUpdatedAt(Instant.now());
        accountRepository.save(account);

        String rawRefresh = generateSecureToken();
        EmployeeSession session = new EmployeeSession();
        session.setAccount(account);
        session.setRefreshTokenHash(sha256(rawRefresh));
        session.setUserAgent(userAgent != null ? userAgent.substring(0, Math.min(390, userAgent.length())) : null);
        session.setIpAddress(ipAddress);
        session.setExpiresAt(Instant.now().plusMillis(properties.jwt().refreshExpirationMs()));
        sessionRepository.save(session);

        EmployeeUserDto dto = buildEmployeeUserDto(account, existingOpt.orElse(null));
        String accessToken = jwtService.generateEmployeeToken(
                account.getId(), account.getTenantId(), account.getEmployeeCode(), account.getExternalEmployeeId(), dto.fullName());

        return new LoginResponse(accessToken, rawRefresh, jwtService.getExpirationMs(), dto);
    }

    @Transactional
    public LoginResponse refresh(String rawRefreshToken) {
        String hash = sha256(rawRefreshToken);
        EmployeeSession session = sessionRepository.findByRefreshTokenHash(hash)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_SESSION", "Refresh token is invalid."));

        if (session.isRevoked() || session.getExpiresAt().isBefore(Instant.now())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "SESSION_EXPIRED", "Session has expired. Please login again.");
        }

        EmployeeAccount account = session.getAccount();
        if (!"ACTIVE".equalsIgnoreCase(account.getAccountStatus())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_DEACTIVATED", "Account is deactivated.");
        }
        if (!existingDbService.isTenantActive(account.getTenantId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "TENANT_SUSPENDED", "Organization workspace is suspended.");
        }

        ExistingEmployee existing = existingDbService.findByExternalId(account.getExternalEmployeeId()).orElse(null);
        if (existing != null && !"active".equalsIgnoreCase(existing.status())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "EMPLOYEE_INACTIVE", "Employment status is not active.");
        }

        EmployeeUserDto dto = buildEmployeeUserDto(account, existing);
        String newAccess = jwtService.generateEmployeeToken(
                account.getId(), account.getTenantId(), account.getEmployeeCode(), account.getExternalEmployeeId(), dto.fullName());

        return new LoginResponse(newAccess, rawRefreshToken, jwtService.getExpirationMs(), dto);
    }

    @Transactional
    public void logout(Long accountId, String rawRefreshToken) {
        if (rawRefreshToken != null && !rawRefreshToken.isBlank()) {
            sessionRepository.findByRefreshTokenHash(sha256(rawRefreshToken)).ifPresent(s -> {
                if (s.getAccount().getId().equals(accountId)) {
                    s.setRevoked(true);
                    sessionRepository.save(s);
                }
            });
        } else if (accountId != null) {
            var active = sessionRepository.findByAccountIdAndRevokedFalse(accountId);
            active.forEach(s -> s.setRevoked(true));
            sessionRepository.saveAll(active);
        }
    }

    @Transactional
    public Map<String, Object> createForgotPasswordToken(String rawEmployeeId) {
        return requestForgotPasswordOtp(null, rawEmployeeId);
    }

    @Transactional
    public Map<String, Object> requestForgotPasswordOtp(String tenantId, String identifier) {
        Optional<EmployeeAccount> opt = resolveAccountByLoginOrEmail(tenantId, identifier);
        if (opt.isEmpty()) {
            return Map.of(
                    "message", "If an active employee account matches your input, a 6-digit OTP has been sent to the registered email.",
                    "otpSent", false
            );
        }
        EmployeeAccount account = opt.get();
        if (!"ACTIVE".equalsIgnoreCase(account.getAccountStatus())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_DEACTIVATED", "Deactivated accounts cannot reset passwords. Contact Admin.");
        }
        String email = resolveRegisteredEmail(account);
        String name = existingDbService.findByExternalId(account.getExternalEmployeeId())
                .map(ExistingEmployee::name)
                .orElse(account.getEmployeeCode());
        return otpService.issueOtp(
                account.getTenantId(), "EMPLOYEE", account.getEmployeeCode(), email, name, OtpService.PURPOSE_FORGOT_PASSWORD);
    }

    @Transactional(noRollbackFor = ApiException.class)
    public Map<String, Object> verifyForgotPasswordOtp(String tenantId, String identifier, String otp) {
        EmployeeAccount account = resolveAccountByLoginOrEmail(tenantId, identifier)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "INVALID_OTP", "Account or OTP is invalid."));
        String verifyToken = otpService.verifyOtp(
                account.getTenantId(), "EMPLOYEE", account.getEmployeeCode(), OtpService.PURPOSE_FORGOT_PASSWORD, otp);
        return Map.of("verified", true, "verificationToken", verifyToken);
    }

    @Transactional(noRollbackFor = ApiException.class)
    public void resetPasswordWithOtp(OtpPasswordResetRequest req) {
        validatePasswordStrength(req.newPassword());
        EmployeeAccount account = resolveAccountByLoginOrEmail(req.tenantId(), req.identifier())
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "INVALID_ACCOUNT", "Account not found."));
        if (!"ACTIVE".equalsIgnoreCase(account.getAccountStatus())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_DEACTIVATED", "Account is deactivated.");
        }
        otpService.consumeVerifiedOtpOrCode(
                account.getTenantId(), "EMPLOYEE", account.getEmployeeCode(),
                OtpService.PURPOSE_FORGOT_PASSWORD, req.verificationToken(), req.otp());

        account.setPasswordHash(passwordEncoder.encode(req.newPassword()));
        account.setMustChangePassword(false);
        account.setFailedLoginAttempts(0);
        account.setLockedUntil(null);
        account.setUpdatedAt(Instant.now());
        accountRepository.save(account);

        var active = sessionRepository.findByAccountIdAndRevokedFalse(account.getId());
        active.forEach(s -> s.setRevoked(true));
        sessionRepository.saveAll(active);

        auditService.log(account.getTenantId(), null, "EMPLOYEE", account.getEmployeeCode(), java.time.LocalDate.now(),
                "PASSWORD_RESET_OTP", null, null, null, null, null, null,
                "Password reset via email OTP; revoked " + active.size() + " session(s)",
                account.getEmployeeCode(), "EMPLOYEE", null, null, null, null, null);
    }

    @Transactional
    public void resetPassword(ResetPasswordRequest req) {
        validatePasswordStrength(req.newPassword());
        PasswordResetToken token = resetTokenRepository.findByTokenHash(sha256(req.token()))
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "INVALID_TOKEN", "Reset token is invalid."));
        if (token.isUsed() || token.getExpiresAt().isBefore(Instant.now())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "TOKEN_EXPIRED", "Reset token has expired or already been used.");
        }
        EmployeeAccount account = token.getAccount();
        account.setPasswordHash(passwordEncoder.encode(req.newPassword()));
        account.setMustChangePassword(false);
        account.setFailedLoginAttempts(0);
        account.setLockedUntil(null);
        account.setUpdatedAt(Instant.now());
        accountRepository.save(account);

        token.setUsed(true);
        resetTokenRepository.save(token);

        var active = sessionRepository.findByAccountIdAndRevokedFalse(account.getId());
        active.forEach(s -> s.setRevoked(true));
        sessionRepository.saveAll(active);
    }

    @Transactional
    public Map<String, Object> requestChangePasswordOtp(Long accountId) {
        EmployeeAccount account = accountRepository.findById(accountId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Account not found."));
        String email = resolveRegisteredEmail(account);
        String name = existingDbService.findByExternalId(account.getExternalEmployeeId())
                .map(ExistingEmployee::name)
                .orElse(account.getEmployeeCode());
        return otpService.issueOtp(
                account.getTenantId(), "EMPLOYEE", account.getEmployeeCode(), email, name, OtpService.PURPOSE_CHANGE_PASSWORD);
    }

    @Transactional(noRollbackFor = ApiException.class)
    public Map<String, Object> verifyChangePasswordOtp(Long accountId, String otp) {
        EmployeeAccount account = accountRepository.findById(accountId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Account not found."));
        String verifyToken = otpService.verifyOtp(
                account.getTenantId(), "EMPLOYEE", account.getEmployeeCode(), OtpService.PURPOSE_CHANGE_PASSWORD, otp);
        return Map.of("verified", true, "verificationToken", verifyToken);
    }

    @Transactional(noRollbackFor = ApiException.class)
    public void changeOwnPassword(Long accountId, ChangePasswordRequest req) {
        validatePasswordStrength(req.newPassword());
        EmployeeAccount account = accountRepository.findById(accountId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Account not found."));
        if (!passwordEncoder.matches(req.currentPassword(), account.getPasswordHash())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_PASSWORD", "Current password is incorrect.");
        }
        var sec = tenantSettingsService.getOrCreateSecuritySettings(account.getTenantId());
        if (sec.isEmailOtpRequiredForChange()) {
            otpService.consumeVerifiedOtpOrCode(
                    account.getTenantId(), "EMPLOYEE", account.getEmployeeCode(),
                    OtpService.PURPOSE_CHANGE_PASSWORD, req.verificationToken(), req.otp());
        }
        account.setPasswordHash(passwordEncoder.encode(req.newPassword()));
        account.setMustChangePassword(false);
        account.setUpdatedAt(Instant.now());
        accountRepository.save(account);

        var active = sessionRepository.findByAccountIdAndRevokedFalse(account.getId());
        active.forEach(s -> s.setRevoked(true));
        sessionRepository.saveAll(active);

        auditService.log(account.getTenantId(), null, "EMPLOYEE", account.getEmployeeCode(), java.time.LocalDate.now(),
                "PASSWORD_CHANGED_OTP", null, null, null, null, null, null,
                "Password changed with OTP verification", account.getEmployeeCode(), "EMPLOYEE", null, null, null, null, null);
    }

    public String resolveRegisteredEmail(EmployeeAccount account) {
        Optional<ExistingEmployee> existing = existingDbService.findByExternalId(account.getExternalEmployeeId());
        if (existing.isPresent() && existing.get().email() != null && !existing.get().email().isBlank()) {
            return existing.get().email().trim();
        }
        return profileRepository.findByAccountId(account.getId())
                .map(EmployeeProfile::getPersonalEmail)
                .filter(e -> e != null && !e.isBlank())
                .orElse(null);
    }

    public Optional<EmployeeAccount> resolveAccountByLoginOrEmail(String tenantId, String identifier) {
        if (identifier == null || identifier.isBlank()) return Optional.empty();
        String trimmed = identifier.trim();
        if (!trimmed.contains("@")) {
            return resolveAccountByLoginId(tenantId, trimmed);
        }
        List<EmployeeAccount> matched = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        for (ExistingEmployee emp : existingDbService.findByEmail(tenantId, trimmed)) {
            accountRepository.findByExternalEmployeeId(emp.id()).ifPresent(acc -> {
                if (tenantId == null || tenantId.isBlank() || OtmsExistingDbService.normalizeTenant(tenantId).equalsIgnoreCase(acc.getTenantId())) {
                    if (seen.add(acc.getId())) matched.add(acc);
                }
            });
        }
        for (EmployeeProfile prof : profileRepository.findByPersonalEmailIgnoreCase(trimmed)) {
            EmployeeAccount acc = prof.getAccount();
            if (acc != null && (tenantId == null || tenantId.isBlank() || OtmsExistingDbService.normalizeTenant(tenantId).equalsIgnoreCase(acc.getTenantId()))) {
                if (seen.add(acc.getId())) matched.add(acc);
            }
        }
        if (matched.size() > 1) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "TENANT_REQUIRED",
                    "Multiple organizations use this email address. Please enter your Company / Tenant ID.");
        }
        return matched.stream().findFirst();
    }

    public void validatePasswordStrength(String password) {
        if (password == null || password.length() < 8) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "WEAK_PASSWORD", "Password must be at least 8 characters long.");
        }
        boolean hasUpper = password.chars().anyMatch(Character::isUpperCase);
        boolean hasLower = password.chars().anyMatch(Character::isLowerCase);
        boolean hasDigit = password.chars().anyMatch(Character::isDigit);
        boolean hasSpecial = password.chars().anyMatch(c -> !Character.isLetterOrDigit(c));
        if (!hasUpper || !hasLower || !hasDigit || !hasSpecial) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "WEAK_PASSWORD",
                    "Password must include uppercase, lowercase, a digit, and a special character.");
        }
    }

    public EmployeeUserDto buildEmployeeUserDto(EmployeeAccount account, ExistingEmployee existing) {
        if (existing == null) {
            existing = existingDbService.findByExternalId(account.getExternalEmployeeId()).orElse(null);
        }
        String tid = account.getTenantId();
        var settings = existingDbService.getCompanySettings(tid);
        WorkplaceLocationDto workplace = assignmentRepository
                .findByTenantIdAndSubjectTypeAndSubjectIdIgnoreCase(tid, "EMPLOYEE", account.getEmployeeCode())
                .filter(a -> a.isActive() && a.getLocation() != null && a.getLocation().isActive())
                .map(a -> toLocationDto(a.getLocation()))
                .orElse(null);

        return new EmployeeUserDto(
                account.getId(),
                tid,
                settings.companyName(),
                account.getExternalEmployeeId(),
                account.getEmployeeCode(),
                existing != null ? existing.name() : account.getEmployeeCode(),
                existing != null ? existing.email() : null,
                existing != null ? existing.phone() : null,
                existing != null ? existing.department() : null,
                existing != null ? existing.designation() : null,
                existing != null ? existing.joinDate() : null,
                existing != null ? existing.status() : "unknown",
                account.getAccountStatus(),
                account.isMustChangePassword(),
                workplace
        );
    }

    public WorkplaceLocationDto toLocationDto(WorkplaceLocation l) {
        return new WorkplaceLocationDto(
                l.getId(), l.getLocationCode(), l.getName(), l.getAddress(),
                l.getLatitude(), l.getLongitude(), l.getRadiusMeters(), l.getMaxAccuracyMeters(), l.isActive()
        );
    }

    public Optional<EmployeeAccount> resolveAccountByLoginId(String tenantId, String rawInput) {
        if (rawInput == null || rawInput.isBlank()) return Optional.empty();
        String trimmed = rawInput.trim();
        List<String> candidates = new ArrayList<>();
        candidates.add(trimmed);
        Integer num = OtmsExistingDbService.extractEmployeeNumber(trimmed);
        if (num != null) {
            candidates.add("EMP-" + num);
            candidates.add(String.format("EMP-%05d", num));
            candidates.add(String.format("EMP-%03d", num));
            candidates.add(String.format("EMP%05d", num));
            candidates.add(String.format("EMP%03d", num));
        }

        if (tenantId != null && !tenantId.isBlank()) {
            String tid = OtmsExistingDbService.normalizeTenant(tenantId);
            for (String code : candidates) {
                Optional<EmployeeAccount> found = accountRepository.findByTenantIdAndEmployeeCodeIgnoreCase(tid, code);
                if (found.isPresent()) return found;
            }
            return Optional.empty();
        }

        // Without tenantId: resolve uniquely; if multiple companies share same employee code, require Company ID
        Set<Long> matchedIds = new HashSet<>();
        List<EmployeeAccount> matched = new ArrayList<>();
        for (String code : candidates) {
            for (EmployeeAccount acc : accountRepository.findAllByEmployeeCodeIgnoreCase(code)) {
                if (matchedIds.add(acc.getId())) matched.add(acc);
            }
        }
        if (matched.size() > 1) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "TENANT_REQUIRED",
                    "Multiple organizations use this Employee ID. Please enter your Company / Tenant ID.");
        }
        return matched.stream().findFirst();
    }

    public void ensureProfileAndPrefs(EmployeeAccount account) {
        if (profileRepository.findByAccountId(account.getId()).isEmpty()) {
            EmployeeProfile p = new EmployeeProfile();
            p.setAccount(account);
            profileRepository.save(p);
        }
        if (preferenceRepository.findByAccountId(account.getId()).isEmpty()) {
            EmployeePreference pref = new EmployeePreference();
            pref.setAccount(account);
            preferenceRepository.save(pref);
        }
    }

    private String generateSecureToken() {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public static String sha256(String value) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
