package com.otms.employeeportal.qr;

import com.otms.employeeportal.audit.AuditService;
import com.otms.employeeportal.authentication.EmployeeAuthService;
import com.otms.employeeportal.config.AppProperties;
import com.otms.employeeportal.database.OtmsExistingDbService;
import com.otms.employeeportal.exception.ApiException;
import com.otms.employeeportal.location.WorkplaceLocation;
import com.otms.employeeportal.location.WorkplaceLocationRepository;
import com.otms.employeeportal.settings.CompanySecuritySettings;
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
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

@Service
public class DynamicQrAttendanceService {

    public static final String QR_PREFIX = "OTMS-ATTEND:";
    public static final String PURPOSE_ATTENDANCE_QR = "ATTENDANCE_QR";

    private final AttendanceQrTokenRepository tokenRepository;
    private final AttendanceQrRedemptionRepository redemptionRepository;
    private final WorkplaceLocationRepository locationRepository;
    private final TenantSettingsService settingsService;
    private final AuditService auditService;
    private final SecretKey key;

    public DynamicQrAttendanceService(
            AttendanceQrTokenRepository tokenRepository,
            AttendanceQrRedemptionRepository redemptionRepository,
            WorkplaceLocationRepository locationRepository,
            TenantSettingsService settingsService,
            AuditService auditService,
            AppProperties properties) {
        this.tokenRepository = tokenRepository;
        this.redemptionRepository = redemptionRepository;
        this.locationRepository = locationRepository;
        this.settingsService = settingsService;
        this.auditService = auditService;
        this.key = Keys.hmacShaKeyFor(properties.jwt().secret().getBytes(StandardCharsets.UTF_8));
    }

    @Transactional
    public Map<String, Object> generateFreshQr(String tenantId, Long locationId, Integer intervalSeconds, String adminUsername) {
        String tid = OtmsExistingDbService.normalizeTenant(tenantId);
        CompanySecuritySettings sec = settingsService.getOrCreateSecuritySettings(tid);
        int ttl = intervalSeconds != null
                ? Math.max(15, Math.min(300, intervalSeconds))
                : Math.max(15, Math.min(300, sec.getQrAttendanceRefreshSeconds()));

        WorkplaceLocation location = null;
        if (locationId != null) {
            location = locationRepository.findByIdAndTenantId(locationId, tid)
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Workplace location not found."));
        }

        // Revoke previous active attendance QR tokens for this company so stale snapshots cannot be reused
        List<AttendanceQrToken> previous = tokenRepository.findByTenantIdAndRevokedFalse(tid);
        if (!previous.isEmpty()) {
            previous.forEach(t -> t.setRevoked(true));
            tokenRepository.saveAll(previous);
        }

        String tokenId = UUID.randomUUID().toString();
        Instant now = Instant.now();
        Instant expiresAt = now.plusSeconds(ttl);

        Map<String, Object> claims = new HashMap<>();
        claims.put("purpose", PURPOSE_ATTENDANCE_QR);
        claims.put("tenantId", tid);
        if (location != null) {
            claims.put("locationId", location.getId());
            claims.put("locationName", location.getName());
        }

        String jwt = Jwts.builder()
                .id(tokenId)
                .subject("COMPANY_ATTENDANCE_QR")
                .claims(claims)
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiresAt))
                .signWith(key)
                .compact();

        String qrPayload = QR_PREFIX + jwt;

        AttendanceQrToken entity = new AttendanceQrToken();
        entity.setTenantId(tid);
        entity.setTokenId(tokenId);
        entity.setTokenHash(EmployeeAuthService.sha256(jwt));
        entity.setLocationId(location != null ? location.getId() : null);
        entity.setCreatedByAdmin(adminUsername);
        entity.setRefreshIntervalSeconds(ttl);
        entity.setExpiresAt(expiresAt);
        entity.setRevoked(false);
        tokenRepository.save(entity);

        auditService.log(tid, null, "ADMIN", adminUsername, LocalDate.now(), "ATTENDANCE_QR_GENERATED",
                null, "ACTIVE", null, null, null, null,
                "Generated dynamic attendance QR (" + tokenId + ") valid for " + ttl + "s",
                adminUsername, "ADMIN", null, null, null, null, null);

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("tokenId", tokenId);
        res.put("tenantId", tid);
        res.put("qrToken", qrPayload);
        res.put("locationId", location != null ? location.getId() : null);
        res.put("locationName", location != null ? location.getName() : "Company General");
        res.put("refreshIntervalSeconds", ttl);
        res.put("expiresAt", expiresAt.toString());
        res.put("generatedAt", now.toString());
        return res;
    }

    @Transactional
    public void revokeActiveTokens(String tenantId, String adminUsername) {
        String tid = OtmsExistingDbService.normalizeTenant(tenantId);
        List<AttendanceQrToken> active = tokenRepository.findByTenantIdAndRevokedFalse(tid);
        active.forEach(t -> t.setRevoked(true));
        tokenRepository.saveAll(active);
        auditService.log(tid, null, "ADMIN", adminUsername, LocalDate.now(), "ATTENDANCE_QR_REVOKED",
                null, "REVOKED_" + active.size(), null, null, null, null,
                "Revoked active attendance QR tokens", adminUsername, "ADMIN", null, null, null, null, null);
    }

    public record VerifiedAttendanceQr(String tokenId, String tenantId, Long locationId) {}

    @Transactional(noRollbackFor = ApiException.class)
    public VerifiedAttendanceQr verifyAndConsumeForEmployee(
            String rawQrInput,
            String employeeTenantId,
            String employeeCode,
            String ipAddress) {

        String tid = OtmsExistingDbService.normalizeTenant(employeeTenantId);
        if (rawQrInput == null || rawQrInput.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_QR", "QR token is required.");
        }
        String trimmed = rawQrInput.trim();
        if (trimmed.startsWith("OTMS-LOGIN:")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_QR_PURPOSE",
                    "This is a computer web-login QR code, not an attendance QR code.");
        }
        String jwt = trimmed.startsWith(QR_PREFIX) ? trimmed.substring(QR_PREFIX.length()).trim() : trimmed;

        Claims claims;
        try {
            claims = Jwts.parser().verifyWith(key).build().parseSignedClaims(jwt).getPayload();
        } catch (ExpiredJwtException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "QR_EXPIRED", "This company QR code has expired. Please scan the latest QR code.");
        } catch (Exception ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_QR", "Invalid or tampered QR code.");
        }

        String purpose = claims.get("purpose", String.class);
        if (!PURPOSE_ATTENDANCE_QR.equals(purpose)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_QR_PURPOSE",
                    "QR code is not valid for attendance check-in.");
        }

        String tokenId = claims.getId();
        String tokenTenant = OtmsExistingDbService.normalizeTenant(claims.get("tenantId", String.class));
        if (!tid.equalsIgnoreCase(tokenTenant)) {
            auditService.log(tid, null, "EMPLOYEE", employeeCode, LocalDate.now(), "CROSS_COMPANY_QR_REJECTED",
                    null, "REJECTED", null, null, null, null,
                    "Attempted to scan QR belonging to tenant " + tokenTenant,
                    employeeCode, "EMPLOYEE", null, null, null, null, ipAddress);
            throw new ApiException(HttpStatus.FORBIDDEN, "CROSS_COMPANY_QR_REJECTED",
                    "This QR code belongs to another company and cannot be used for your workspace.");
        }

        AttendanceQrToken tokenEntity = tokenRepository.findByTokenId(tokenId)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "INVALID_QR", "QR token is not recognized."));

        if (!EmployeeAuthService.sha256(jwt).equals(tokenEntity.getTokenHash())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_QR", "QR token signature mismatch.");
        }
        if (tokenEntity.isRevoked()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "QR_REVOKED", "This QR code has been replaced or revoked. Scan the current QR code.");
        }
        if (tokenEntity.getExpiresAt().isBefore(Instant.now())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "QR_EXPIRED", "This company QR code has expired. Please scan the refreshed QR code.");
        }

        if (redemptionRepository.existsByTokenIdAndEmployeeCodeIgnoreCase(tokenId, employeeCode)) {
            throw new ApiException(HttpStatus.CONFLICT, "QR_TOKEN_REUSED",
                    "You have already used this QR token. Please wait for the next QR refresh.");
        }

        AttendanceQrRedemption redemption = new AttendanceQrRedemption();
        redemption.setTenantId(tid);
        redemption.setTokenId(tokenId);
        redemption.setEmployeeCode(employeeCode);
        redemptionRepository.save(redemption);

        tokenEntity.setUsedCount(tokenEntity.getUsedCount() + 1);
        tokenRepository.save(tokenEntity);

        return new VerifiedAttendanceQr(tokenId, tid, tokenEntity.getLocationId());
    }

    public Map<String, Object> getActivity(String tenantId) {
        String tid = OtmsExistingDbService.normalizeTenant(tenantId);
        List<Map<String, Object>> tokens = tokenRepository.findTop25ByTenantIdOrderByCreatedAtDesc(tid).stream()
                .map(t -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("tokenId", t.getTokenId());
                    m.put("createdByAdmin", t.getCreatedByAdmin());
                    m.put("refreshIntervalSeconds", t.getRefreshIntervalSeconds());
                    m.put("expiresAt", t.getExpiresAt());
                    m.put("revoked", t.isRevoked());
                    m.put("expired", t.getExpiresAt().isBefore(Instant.now()));
                    m.put("usedCount", t.getUsedCount());
                    m.put("createdAt", t.getCreatedAt());
                    return m;
                })
                .toList();

        List<Map<String, Object>> redemptions = redemptionRepository.findTop50ByTenantIdOrderByRedeemedAtDesc(tid).stream()
                .map(r -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("tokenId", r.getTokenId());
                    m.put("employeeCode", r.getEmployeeCode());
                    m.put("redeemedAt", r.getRedeemedAt());
                    return m;
                })
                .toList();

        return Map.of("tokens", tokens, "redemptions", redemptions);
    }
}
