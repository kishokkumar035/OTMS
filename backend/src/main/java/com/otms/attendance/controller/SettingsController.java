package com.otms.attendance.controller;

import com.otms.attendance.dto.Dtos.SettingsRequest;
import com.otms.attendance.model.CompanySettings;
import com.otms.attendance.repository.CompanySettingsRepository;
import com.otms.attendance.security.JwtAuthFilter.AuthPrincipal;
import com.otms.attendance.service.AdminOtpService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/settings")
public class SettingsController {

    private final CompanySettingsRepository settingsRepository;
    private final PasswordEncoder passwordEncoder;
    private final AdminOtpService adminOtpService;

    @Autowired
    public SettingsController(
            CompanySettingsRepository settingsRepository,
            PasswordEncoder passwordEncoder,
            AdminOtpService adminOtpService) {
        this.settingsRepository = settingsRepository;
        this.passwordEncoder = passwordEncoder;
        this.adminOtpService = adminOtpService;
    }

    public SettingsController(CompanySettingsRepository settingsRepository, PasswordEncoder passwordEncoder) {
        this(settingsRepository, passwordEncoder, null);
    }

    @GetMapping
    public CompanySettings getSettings(Authentication auth) {
        String tenantId = resolveTenant(auth);
        return settingsRepository.findByTenantId(tenantId)
                .or(() -> "TNT-DEFAULT".equals(tenantId) ? settingsRepository.findById("default") : java.util.Optional.empty())
                .orElseGet(() -> {
                    CompanySettings s = new CompanySettings();
                    s.setId("TNT-DEFAULT".equals(tenantId) ? "default" : tenantId);
                    s.setTenantId(tenantId);
                    return settingsRepository.save(s);
                });
    }

    @PutMapping
    public CompanySettings updateSettings(@RequestBody SettingsRequest req, Authentication auth) {
        String tenantId = resolveTenant(auth);
        CompanySettings s = settingsRepository.findByTenantId(tenantId)
                .or(() -> "TNT-DEFAULT".equals(tenantId) ? settingsRepository.findById("default") : java.util.Optional.empty())
                .orElseGet(CompanySettings::new);

        if (s.getId() == null) s.setId("TNT-DEFAULT".equals(tenantId) ? "default" : tenantId);
        s.setTenantId(tenantId);
        if (req.companyName() != null && !req.companyName().isBlank()) s.setCompanyName(req.companyName().trim());
        s.setCompanyTagline(req.companyTagline() != null ? req.companyTagline() : "");
        s.setAddress(req.address() != null ? req.address() : "");
        s.setPhone(req.phone() != null ? req.phone() : "");
        s.setEmail(req.email() != null ? req.email() : "");
        s.setWorkStartTime(normalizeTime(req.workStartTime(), "09:30:00"));
        s.setWorkEndTime(normalizeTime(req.workEndTime(), "18:30:00"));
        if (req.appVersion() != null && !req.appVersion().isBlank()) s.setAppVersion(req.appVersion().trim());
        if (Boolean.TRUE.equals(req.clearKioskPin())) {
            s.setKioskPinHash(null);
        } else if (req.kioskPin() != null && !req.kioskPin().isBlank()) {
            s.setKioskPinHash(passwordEncoder.encode(req.kioskPin().trim()));
        }
        return settingsRepository.save(s);
    }

    @PutMapping("/email-security")
    public CompanySettings updateEmailAndSecurity(@RequestBody Map<String, Object> body, Authentication auth) {
        String tenantId = resolveTenant(auth);
        CompanySettings s = settingsRepository.findByTenantId(tenantId)
                .or(() -> "TNT-DEFAULT".equals(tenantId) ? settingsRepository.findById("default") : java.util.Optional.empty())
                .orElseGet(CompanySettings::new);
        if (s.getId() == null) s.setId("TNT-DEFAULT".equals(tenantId) ? "default" : tenantId);
        s.setTenantId(tenantId);

        if (body.get("smtpHost") != null) s.setSmtpHost(body.get("smtpHost").toString().trim());
        if (body.get("smtpPort") instanceof Number n) s.setSmtpPort(n.intValue());
        if (body.get("smtpUsername") != null) s.setSmtpUsername(body.get("smtpUsername").toString().trim());
        if (Boolean.TRUE.equals(body.get("clearSmtpPassword"))) {
            s.setSmtpPasswordEnc(null);
        } else if (body.get("smtpPassword") != null && !body.get("smtpPassword").toString().isBlank() && adminOtpService != null) {
            s.setSmtpPasswordEnc(adminOtpService.encryptSecret(body.get("smtpPassword").toString()));
        }
        if (body.get("fromEmail") != null) s.setFromEmail(body.get("fromEmail").toString().trim());
        if (body.get("fromName") != null) s.setFromName(body.get("fromName").toString().trim());
        if (body.get("useTls") instanceof Boolean b) s.setSmtpUseTls(b);
        if (body.get("useSsl") instanceof Boolean b) s.setSmtpUseSsl(b);
        if (body.get("emailOtpRequiredForReset") instanceof Boolean b) s.setEmailOtpRequiredForReset(b);
        if (body.get("emailOtpRequiredForChange") instanceof Boolean b) s.setEmailOtpRequiredForChange(b);
        if (body.get("otpExpirySeconds") instanceof Number n) s.setOtpExpirySeconds(n.intValue());
        if (body.get("otpResendCooldownSeconds") instanceof Number n) s.setOtpResendCooldownSeconds(n.intValue());
        if (body.get("otpMaxAttempts") instanceof Number n) s.setOtpMaxAttempts(n.intValue());
        return settingsRepository.save(s);
    }

    private String resolveTenant(Authentication auth) {
        if (auth != null && auth.getPrincipal() instanceof AuthPrincipal p && p.tenantId() != null) {
            return p.tenantId();
        }
        return "TNT-DEFAULT";
    }

    private String normalizeTime(String val, String fallback) {
        if (val == null || val.isBlank()) return fallback;
        String trimmed = val.trim();
        return trimmed.length() == 5 ? trimmed + ":00" : trimmed;
    }
}
