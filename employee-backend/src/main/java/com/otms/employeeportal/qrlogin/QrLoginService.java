package com.otms.employeeportal.qrlogin;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.otms.employeeportal.audit.AuditService;
import com.otms.employeeportal.authentication.EmployeeAccount;
import com.otms.employeeportal.authentication.EmployeeAccountRepository;
import com.otms.employeeportal.authentication.EmployeeAuthService;
import com.otms.employeeportal.authentication.EmployeeSession;
import com.otms.employeeportal.authentication.EmployeeSessionRepository;
import com.otms.employeeportal.common.Dtos.EmployeeUserDto;
import com.otms.employeeportal.common.Dtos.LoginResponse;
import com.otms.employeeportal.config.AppProperties;
import com.otms.employeeportal.database.OtmsExistingDbService;
import com.otms.employeeportal.database.OtmsExistingDbService.ExistingEmployee;
import com.otms.employeeportal.exception.ApiException;
import com.otms.employeeportal.mobileadmin.MongoAdminAuthService;
import com.otms.employeeportal.qr.DynamicQrAttendanceService;
import com.otms.employeeportal.security.JwtAuthFilter.AuthPrincipal;
import com.otms.employeeportal.security.JwtService;
import com.otms.employeeportal.settings.TenantSettingsService;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

@Service
public class QrLoginService {

    public static final String LOGIN_QR_PREFIX = "OTMS-LOGIN:";
    public static final String PURPOSE_WEB_LOGIN = "WEB_LOGIN";

    private final QrLoginChallengeRepository challengeRepository;
    private final EmployeeAccountRepository accountRepository;
    private final EmployeeSessionRepository sessionRepository;
    private final EmployeeAuthService employeeAuthService;
    private final MongoAdminAuthService mongoAdminAuthService;
    private final OtmsExistingDbService existingDbService;
    private final TenantSettingsService settingsService;
    private final JwtService jwtService;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;
    private final AppProperties properties;
    private final SecretKey key;
    private final SecureRandom secureRandom = new SecureRandom();

    public QrLoginService(
            QrLoginChallengeRepository challengeRepository,
            EmployeeAccountRepository accountRepository,
            EmployeeSessionRepository sessionRepository,
            EmployeeAuthService employeeAuthService,
            MongoAdminAuthService mongoAdminAuthService,
            OtmsExistingDbService existingDbService,
            TenantSettingsService settingsService,
            JwtService jwtService,
            AuditService auditService,
            ObjectMapper objectMapper,
            AppProperties properties) {
        this.challengeRepository = challengeRepository;
        this.accountRepository = accountRepository;
        this.sessionRepository = sessionRepository;
        this.employeeAuthService = employeeAuthService;
        this.mongoAdminAuthService = mongoAdminAuthService;
        this.existingDbService = existingDbService;
        this.settingsService = settingsService;
        this.jwtService = jwtService;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
        this.properties = properties;
        this.key = Keys.hmacShaKeyFor(properties.jwt().secret().getBytes(StandardCharsets.UTF_8));
    }

    @Transactional
    public Map<String, Object> createChallenge(String portalTypeRaw, String ipAddress, String userAgent) {
        String portalType = portalTypeRaw != null ? portalTypeRaw.trim().toUpperCase() : "EMPLOYEE";
        if (!"ADMIN".equals(portalType) && !"EMPLOYEE".equals(portalType)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PORTAL_TYPE", "portalType must be ADMIN or EMPLOYEE.");
        }

        int ttl = settingsService.getOrCreateSecuritySettings("TNT-DEFAULT").getQrLoginExpirySeconds();
        ttl = Math.max(30, Math.min(600, ttl));

        String challengeId = UUID.randomUUID().toString();
        String pollSecret = generateSecret();
        Instant now = Instant.now();
        Instant expiresAt = now.plusSeconds(ttl);

        String jwt = Jwts.builder()
                .id(challengeId)
                .subject("WEB_LOGIN_CHALLENGE")
                .claim("purpose", PURPOSE_WEB_LOGIN)
                .claim("portalType", portalType)
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiresAt))
                .signWith(key)
                .compact();

        String qrToken = LOGIN_QR_PREFIX + jwt;

        QrLoginChallenge ch = new QrLoginChallenge();
        ch.setChallengeId(challengeId);
        ch.setPollSecretHash(EmployeeAuthService.sha256(pollSecret));
        ch.setQrTokenHash(EmployeeAuthService.sha256(jwt));
        ch.setPortalType(portalType);
        ch.setStatus("PENDING");
        ch.setRequesterIp(ipAddress);
        ch.setRequesterUa(userAgent != null ? userAgent.substring(0, Math.min(390, userAgent.length())) : null);
        ch.setExpiresAt(expiresAt);
        challengeRepository.save(ch);

        return Map.of(
                "challengeId", challengeId,
                "pollSecret", pollSecret,
                "qrToken", qrToken,
                "portalType", portalType,
                "expiresAt", expiresAt.toString(),
                "expiresInSeconds", ttl
        );
    }

    @Transactional
    public Map<String, Object> pollStatus(String challengeId, String pollSecret) {
        if (pollSecret == null || pollSecret.isBlank()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "INVALID_POLL_SECRET", "Poll secret is required.");
        }
        QrLoginChallenge ch = challengeRepository.findByChallengeId(challengeId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "CHALLENGE_NOT_FOUND", "Login QR request not found."));

        if (!EmployeeAuthService.sha256(pollSecret.trim()).equals(ch.getPollSecretHash())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "INVALID_POLL_SECRET", "Unauthorized status check.");
        }

        Instant now = Instant.now();
        if (("PENDING".equals(ch.getStatus()) || "SCANNED".equals(ch.getStatus())) && ch.getExpiresAt().isBefore(now)) {
            ch.setStatus("EXPIRED");
            ch.setUpdatedAt(now);
            challengeRepository.save(ch);
        }

        if ("APPROVED".equals(ch.getStatus()) && ch.getIssuedPayloadJson() != null) {
            try {
                Map<String, Object> sessionPayload = objectMapper.readValue(
                        ch.getIssuedPayloadJson(), new TypeReference<Map<String, Object>>() {});
                ch.setStatus("CONSUMED");
                ch.setIssuedPayloadJson(null);
                ch.setUpdatedAt(now);
                challengeRepository.save(ch);
                return Map.of(
                        "challengeId", ch.getChallengeId(),
                        "portalType", ch.getPortalType(),
                        "status", "APPROVED",
                        "session", sessionPayload
                );
            } catch (Exception e) {
                throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "SESSION_READ_ERROR", "Could not read approved session.");
            }
        }

        return Map.of(
                "challengeId", ch.getChallengeId(),
                "portalType", ch.getPortalType(),
                "status", ch.getStatus(),
                "expiresAt", ch.getExpiresAt().toString()
        );
    }

    @Transactional(noRollbackFor = ApiException.class)
    public Map<String, Object> inspectForMobile(String rawQrInput, AuthPrincipal principal) {
        QrLoginChallenge ch = parseAndValidateChallengeForPrincipal(rawQrInput, principal);
        if ("PENDING".equals(ch.getStatus())) {
            ch.setStatus("SCANNED");
            ch.setUpdatedAt(Instant.now());
            challengeRepository.save(ch);
        }
        return Map.of(
                "challengeId", ch.getChallengeId(),
                "portalType", ch.getPortalType(),
                "status", ch.getStatus(),
                "expiresAt", ch.getExpiresAt().toString(),
                "requesterIp", ch.getRequesterIp() != null ? ch.getRequesterIp() : "Unknown",
                "requesterUa", ch.getRequesterUa() != null ? ch.getRequesterUa() : "Web Browser",
                "accountCode", principal.subjectCode(),
                "accountName", principal.fullName() != null ? principal.fullName() : principal.subjectCode(),
                "tenantId", principal.tenantId()
        );
    }

    @Transactional(noRollbackFor = ApiException.class)
    public Map<String, Object> approveFromMobile(String rawQrInput, boolean biometricVerified, AuthPrincipal principal, String ipAddress) {
        if (!biometricVerified) {
            throw new ApiException(HttpStatus.FORBIDDEN, "BIOMETRIC_REQUIRED",
                    "Mobile fingerprint authentication is required before approving computer web login.");
        }

        QrLoginChallenge ch = parseAndValidateChallengeForPrincipal(rawQrInput, principal);
        String tid = OtmsExistingDbService.normalizeTenant(principal.tenantId());
        if (!existingDbService.isTenantActive(tid)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "TENANT_SUSPENDED", "Organization workspace is suspended.");
        }

        Object sessionObj;
        if ("ADMIN".equals(ch.getPortalType())) {
            sessionObj = mongoAdminAuthService.issueAdminSessionForApprovedQr(principal.subjectCode(), tid);
        } else {
            EmployeeAccount account = accountRepository.findById(principal.accountId())
                    .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "ACCOUNT_NOT_FOUND", "Employee account not found."));
            if (!"ACTIVE".equalsIgnoreCase(account.getAccountStatus())) {
                throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_DEACTIVATED", "Employee account is deactivated.");
            }
            if (!tid.equalsIgnoreCase(account.getTenantId())) {
                throw new ApiException(HttpStatus.FORBIDDEN, "TENANT_MISMATCH", "Tenant ownership mismatch.");
            }
            ExistingEmployee existing = existingDbService.findByExternalId(account.getExternalEmployeeId()).orElse(null);
            if (existing != null && !"active".equalsIgnoreCase(existing.status())) {
                throw new ApiException(HttpStatus.FORBIDDEN, "EMPLOYEE_INACTIVE", "Employment status is not active.");
            }
            EmployeeUserDto empDto = employeeAuthService.buildEmployeeUserDto(account, existing);
            String accessToken = jwtService.generateEmployeeToken(
                    account.getId(), account.getTenantId(), account.getEmployeeCode(), account.getExternalEmployeeId(), empDto.fullName());
            String rawRefresh = generateSecret();
            EmployeeSession sess = new EmployeeSession();
            sess.setAccount(account);
            sess.setRefreshTokenHash(EmployeeAuthService.sha256(rawRefresh));
            sess.setUserAgent(ch.getRequesterUa());
            sess.setIpAddress(ch.getRequesterIp());
            sess.setExpiresAt(Instant.now().plusMillis(properties.jwt().refreshExpirationMs()));
            sessionRepository.save(sess);

            sessionObj = new LoginResponse(accessToken, rawRefresh, jwtService.getExpirationMs(), empDto);
        }

        try {
            ch.setIssuedPayloadJson(objectMapper.writeValueAsString(sessionObj));
        } catch (Exception e) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "SERIALIZATION_ERROR", "Failed to prepare web session.");
        }
        ch.setStatus("APPROVED");
        ch.setApprovedTenantId(tid);
        ch.setApprovedSubjectId(principal.subjectCode());
        ch.setApprovedRole(principal.role());
        ch.setUpdatedAt(Instant.now());
        challengeRepository.save(ch);

        auditService.log(tid, null, ch.getPortalType(), principal.subjectCode(), LocalDate.now(),
                "QR_WEB_LOGIN_APPROVED", null, "APPROVED", null, null, null, null,
                "Approved " + ch.getPortalType() + " web login challenge " + ch.getChallengeId(),
                principal.subjectCode(), principal.principalType(), null, null, null, null, ipAddress);

        return Map.of(
                "status", "APPROVED",
                "portalType", ch.getPortalType(),
                "message", ch.getPortalType() + " web portal login approved."
        );
    }

    @Transactional(noRollbackFor = ApiException.class)
    public Map<String, Object> rejectFromMobile(String rawQrInput, AuthPrincipal principal, String ipAddress) {
        QrLoginChallenge ch = parseAndValidateChallengeForPrincipal(rawQrInput, principal);
        ch.setStatus("REJECTED");
        ch.setApprovedTenantId(principal.tenantId());
        ch.setApprovedSubjectId(principal.subjectCode());
        ch.setUpdatedAt(Instant.now());
        challengeRepository.save(ch);

        auditService.log(OtmsExistingDbService.normalizeTenant(principal.tenantId()), null,
                ch.getPortalType(), principal.subjectCode(), LocalDate.now(),
                "QR_WEB_LOGIN_REJECTED", null, "REJECTED", null, null, null, null,
                "Rejected " + ch.getPortalType() + " web login challenge " + ch.getChallengeId(),
                principal.subjectCode(), principal.principalType(), null, null, null, null, ipAddress);

        return Map.of("status", "REJECTED", "message", "Web login request rejected.");
    }

    private QrLoginChallenge parseAndValidateChallengeForPrincipal(String rawQrInput, AuthPrincipal principal) {
        if (rawQrInput == null || rawQrInput.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_QR", "QR login token is required.");
        }
        String trimmed = rawQrInput.trim();
        if (trimmed.startsWith(DynamicQrAttendanceService.QR_PREFIX)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_QR_PURPOSE",
                    "This is an Attendance QR code. Use Company QR Check-In instead of Web Login.");
        }
        String jwt = trimmed.startsWith(LOGIN_QR_PREFIX) ? trimmed.substring(LOGIN_QR_PREFIX.length()).trim() : trimmed;

        Claims claims;
        try {
            claims = Jwts.parser().verifyWith(key).build().parseSignedClaims(jwt).getPayload();
        } catch (ExpiredJwtException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "QR_LOGIN_EXPIRED", "This login QR code has expired. Generate a new QR on the computer.");
        } catch (Exception ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_QR", "Invalid login QR code.");
        }

        String purpose = claims.get("purpose", String.class);
        if (!PURPOSE_WEB_LOGIN.equals(purpose)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_QR_PURPOSE", "QR code is not valid for web login.");
        }

        String challengeId = claims.getId();
        QrLoginChallenge ch = challengeRepository.findByChallengeId(challengeId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "CHALLENGE_NOT_FOUND", "Login QR challenge not found."));

        if (!EmployeeAuthService.sha256(jwt).equals(ch.getQrTokenHash())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_QR", "QR token signature mismatch.");
        }

        Instant now = Instant.now();
        if (ch.getExpiresAt().isBefore(now)) {
            if ("PENDING".equals(ch.getStatus()) || "SCANNED".equals(ch.getStatus())) {
                ch.setStatus("EXPIRED");
                ch.setUpdatedAt(now);
                challengeRepository.save(ch);
            }
            throw new ApiException(HttpStatus.BAD_REQUEST, "QR_LOGIN_EXPIRED", "This login QR code has expired.");
        }

        if (!"PENDING".equals(ch.getStatus()) && !"SCANNED".equals(ch.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "QR_ALREADY_PROCESSED",
                    "This login QR code has already been " + ch.getStatus().toLowerCase() + ".");
        }

        // Strict Role Verification: Mobile account role must match requested web portal
        if ("ADMIN".equals(ch.getPortalType()) && !principal.isAdmin()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ROLE_MISMATCH",
                    "This QR code is for Admin Portal login, but your mobile app is logged in as an Employee.");
        }
        if ("EMPLOYEE".equals(ch.getPortalType()) && !principal.isEmployee()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ROLE_MISMATCH",
                    "This QR code is for Employee Portal login, but your mobile app is logged in as an Admin.");
        }

        return ch;
    }

    private String generateSecret() {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
