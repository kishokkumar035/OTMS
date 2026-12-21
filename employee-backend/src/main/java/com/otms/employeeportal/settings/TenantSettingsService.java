package com.otms.employeeportal.settings;

import com.otms.employeeportal.audit.AuditService;
import com.otms.employeeportal.config.AppProperties;
import com.otms.employeeportal.database.OtmsExistingDbService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class TenantSettingsService {

    private final CompanyNotificationSettingsRepository notificationSettingsRepo;
    private final CompanySecuritySettingsRepository securitySettingsRepo;
    private final AuditService auditService;
    private final SecretKeySpec aesKey;
    private final SecureRandom secureRandom = new SecureRandom();

    public TenantSettingsService(
            CompanyNotificationSettingsRepository notificationSettingsRepo,
            CompanySecuritySettingsRepository securitySettingsRepo,
            AuditService auditService,
            AppProperties properties) {
        this.notificationSettingsRepo = notificationSettingsRepo;
        this.securitySettingsRepo = securitySettingsRepo;
        this.auditService = auditService;
        this.aesKey = deriveKey(properties.jwt().secret());
    }

    public CompanyNotificationSettings getOrCreateNotificationSettings(String tenantId) {
        String tid = OtmsExistingDbService.normalizeTenant(tenantId);
        return notificationSettingsRepo.findByTenantId(tid).orElseGet(() -> {
            CompanyNotificationSettings s = new CompanyNotificationSettings();
            s.setTenantId(tid);
            return notificationSettingsRepo.save(s);
        });
    }

    public CompanySecuritySettings getOrCreateSecuritySettings(String tenantId) {
        String tid = OtmsExistingDbService.normalizeTenant(tenantId);
        return securitySettingsRepo.findByTenantId(tid).orElseGet(() -> {
            CompanySecuritySettings s = new CompanySecuritySettings();
            s.setTenantId(tid);
            return securitySettingsRepo.save(s);
        });
    }

    @Transactional
    public CompanyNotificationSettings updateNotificationSettings(String tenantId, Map<String, Object> body, String adminUsername) {
        String tid = OtmsExistingDbService.normalizeTenant(tenantId);
        CompanyNotificationSettings s = getOrCreateNotificationSettings(tid);

        if (body.get("emailEnabled") instanceof Boolean b) s.setEmailEnabled(b);
        if (body.get("remindersEnabled") instanceof Boolean b) s.setRemindersEnabled(b);
        if (body.get("beforeStartMinutes") instanceof Number n) s.setBeforeStartMinutes(Math.max(1, Math.min(180, n.intValue())));
        if (body.get("beforeEndMinutes") instanceof Number n) s.setBeforeEndMinutes(Math.max(1, Math.min(180, n.intValue())));
        if (body.get("leaveEmailsEnabled") instanceof Boolean b) s.setLeaveEmailsEnabled(b);
        if (body.get("attendanceEmailsEnabled") instanceof Boolean b) s.setAttendanceEmailsEnabled(b);
        if (body.get("registrationEmailsEnabled") instanceof Boolean b) s.setRegistrationEmailsEnabled(b);

        if (body.get("providerPreset") != null) {
            String preset = body.get("providerPreset").toString().trim().toUpperCase();
            s.setProviderPreset(preset);
            if ("GMAIL".equals(preset) && isBlank(body.get("smtpHost"))) {
                s.setSmtpHost("smtp.gmail.com");
                s.setSmtpPort(587);
                s.setUseTls(true);
                s.setUseSsl(false);
            } else if ("WORKMAIL".equals(preset) && isBlank(body.get("smtpHost"))) {
                s.setSmtpHost("smtp.mail.us-east-1.awsapps.com");
                s.setSmtpPort(465);
                s.setUseTls(false);
                s.setUseSsl(true);
            } else if ("MICROSOFT_365".equals(preset) && isBlank(body.get("smtpHost"))) {
                s.setSmtpHost("smtp.office365.com");
                s.setSmtpPort(587);
                s.setUseTls(true);
                s.setUseSsl(false);
            }
        }
        if (body.get("smtpHost") != null) s.setSmtpHost(nullIfBlank(body.get("smtpHost").toString()));
        if (body.get("smtpPort") instanceof Number n) s.setSmtpPort(n.intValue());
        if (body.get("smtpUsername") != null) s.setSmtpUsername(nullIfBlank(body.get("smtpUsername").toString()));
        if (body.get("fromEmail") != null) s.setFromEmail(nullIfBlank(body.get("fromEmail").toString()));
        if (body.get("fromName") != null) s.setFromName(nullIfBlank(body.get("fromName").toString()));
        if (body.get("useTls") instanceof Boolean b) s.setUseTls(b);
        if (body.get("useSsl") instanceof Boolean b) s.setUseSsl(b);

        if (Boolean.TRUE.equals(body.get("clearSmtpPassword"))) {
            s.setSmtpPasswordEnc(null);
        } else if (body.get("smtpPassword") != null && !body.get("smtpPassword").toString().isBlank()) {
            s.setSmtpPasswordEnc(encrypt(body.get("smtpPassword").toString()));
        }

        s.setUpdatedAt(Instant.now());
        CompanyNotificationSettings saved = notificationSettingsRepo.save(s);
        auditService.log(tid, null, "SETTINGS", tid, LocalDate.now(), "NOTIFICATION_SETTINGS_UPDATED",
                null, saved.getProviderPreset(), null, null, null, null,
                "Reminders=" + saved.isRemindersEnabled() + ", StartMin=" + saved.getBeforeStartMinutes() + ", EndMin=" + saved.getBeforeEndMinutes(),
                adminUsername, "ADMIN", null, null, null, null, null);
        return saved;
    }

    @Transactional
    public CompanySecuritySettings updateSecuritySettings(String tenantId, Map<String, Object> body, String adminUsername) {
        String tid = OtmsExistingDbService.normalizeTenant(tenantId);
        CompanySecuritySettings s = getOrCreateSecuritySettings(tid);

        if (body.get("emailOtpRequiredForReset") instanceof Boolean b) s.setEmailOtpRequiredForReset(b);
        if (body.get("emailOtpRequiredForChange") instanceof Boolean b) s.setEmailOtpRequiredForChange(b);
        if (body.get("otpExpirySeconds") instanceof Number n) s.setOtpExpirySeconds(Math.max(60, Math.min(1800, n.intValue())));
        if (body.get("otpResendCooldownSeconds") instanceof Number n) s.setOtpResendCooldownSeconds(Math.max(15, Math.min(300, n.intValue())));
        if (body.get("otpMaxAttempts") instanceof Number n) s.setOtpMaxAttempts(Math.max(3, Math.min(10, n.intValue())));
        if (body.get("otpRateLimitPerHour") instanceof Number n) s.setOtpRateLimitPerHour(Math.max(3, Math.min(60, n.intValue())));
        if (body.get("qrLoginExpirySeconds") instanceof Number n) s.setQrLoginExpirySeconds(Math.max(30, Math.min(600, n.intValue())));
        if (body.get("qrAttendanceRefreshSeconds") instanceof Number n) s.setQrAttendanceRefreshSeconds(Math.max(15, Math.min(300, n.intValue())));

        s.setUpdatedAt(Instant.now());
        CompanySecuritySettings saved = securitySettingsRepo.save(s);
        auditService.log(tid, null, "SETTINGS", tid, LocalDate.now(), "SECURITY_SETTINGS_UPDATED",
                null, "OTP_EXP_" + saved.getOtpExpirySeconds() + "s", null, null, null, null,
                "ResetOTP=" + saved.isEmailOtpRequiredForReset() + ", ChangeOTP=" + saved.isEmailOtpRequiredForChange(),
                adminUsername, "ADMIN", null, null, null, null, null);
        return saved;
    }

    public String decryptSmtpPassword(CompanyNotificationSettings settings) {
        if (settings == null || settings.getSmtpPasswordEnc() == null || settings.getSmtpPasswordEnc().isBlank()) {
            return null;
        }
        return decrypt(settings.getSmtpPasswordEnc());
    }

    public Map<String, Object> toNotificationSettingsDto(CompanyNotificationSettings s) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("tenantId", s.getTenantId());
        m.put("emailEnabled", s.isEmailEnabled());
        m.put("remindersEnabled", s.isRemindersEnabled());
        m.put("beforeStartMinutes", s.getBeforeStartMinutes());
        m.put("beforeEndMinutes", s.getBeforeEndMinutes());
        m.put("leaveEmailsEnabled", s.isLeaveEmailsEnabled());
        m.put("attendanceEmailsEnabled", s.isAttendanceEmailsEnabled());
        m.put("registrationEmailsEnabled", s.isRegistrationEmailsEnabled());
        m.put("providerPreset", s.getProviderPreset());
        m.put("smtpHost", s.getSmtpHost() != null ? s.getSmtpHost() : "");
        m.put("smtpPort", s.getSmtpPort() != null ? s.getSmtpPort() : 587);
        m.put("smtpUsername", s.getSmtpUsername() != null ? s.getSmtpUsername() : "");
        m.put("smtpPasswordConfigured", s.getSmtpPasswordEnc() != null && !s.getSmtpPasswordEnc().isBlank());
        m.put("fromEmail", s.getFromEmail() != null ? s.getFromEmail() : "");
        m.put("fromName", s.getFromName() != null ? s.getFromName() : "");
        m.put("useTls", s.isUseTls());
        m.put("useSsl", s.isUseSsl());
        m.put("updatedAt", s.getUpdatedAt());
        return m;
    }

    public Map<String, Object> toSecuritySettingsDto(CompanySecuritySettings s) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("tenantId", s.getTenantId());
        m.put("emailOtpRequiredForReset", s.isEmailOtpRequiredForReset());
        m.put("emailOtpRequiredForChange", s.isEmailOtpRequiredForChange());
        m.put("otpExpirySeconds", s.getOtpExpirySeconds());
        m.put("otpResendCooldownSeconds", s.getOtpResendCooldownSeconds());
        m.put("otpMaxAttempts", s.getOtpMaxAttempts());
        m.put("otpRateLimitPerHour", s.getOtpRateLimitPerHour());
        m.put("qrLoginExpirySeconds", s.getQrLoginExpirySeconds());
        m.put("qrAttendanceRefreshSeconds", s.getQrAttendanceRefreshSeconds());
        m.put("updatedAt", s.getUpdatedAt());
        return m;
    }

    private String encrypt(String plain) {
        try {
            byte[] iv = new byte[12];
            secureRandom.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, aesKey, new GCMParameterSpec(128, iv));
            byte[] ct = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            byte[] combined = new byte[iv.length + ct.length];
            System.arraycopy(iv, 0, combined, 0, iv.length);
            System.arraycopy(ct, 0, combined, iv.length, ct.length);
            return Base64.getEncoder().encodeToString(combined);
        } catch (Exception e) {
            throw new IllegalStateException("Encryption failed", e);
        }
    }

    private String decrypt(String encoded) {
        try {
            byte[] combined = Base64.getDecoder().decode(encoded);
            byte[] iv = Arrays.copyOfRange(combined, 0, 12);
            byte[] ct = Arrays.copyOfRange(combined, 12, combined.length);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, aesKey, new GCMParameterSpec(128, iv));
            return new String(cipher.doFinal(ct), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return null;
        }
    }

    private static SecretKeySpec deriveKey(String secret) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(secret.getBytes(StandardCharsets.UTF_8));
            return new SecretKeySpec(Arrays.copyOf(digest, 16), "AES");
        } catch (Exception e) {
            throw new IllegalStateException("Key derivation failed", e);
        }
    }

    private static boolean isBlank(Object obj) {
        return obj == null || obj.toString().isBlank();
    }

    private static String nullIfBlank(String val) {
        if (val == null || val.isBlank()) return null;
        return val.trim();
    }
}
