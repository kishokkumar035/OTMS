package com.otms.employeeportal.settings;

import com.otms.employeeportal.exception.ApiException;
import com.otms.employeeportal.security.JwtAuthFilter.AuthPrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/admin/emp-mgmt/settings")
public class TenantSettingsController {

    private final TenantSettingsService settingsService;
    private final EmailDispatchService emailDispatchService;

    public TenantSettingsController(TenantSettingsService settingsService, EmailDispatchService emailDispatchService) {
        this.settingsService = settingsService;
        this.emailDispatchService = emailDispatchService;
    }

    @GetMapping("/notifications")
    public ResponseEntity<?> getNotificationSettings(Authentication auth) {
        AuthPrincipal admin = requireAdmin(auth);
        return ResponseEntity.ok(settingsService.toNotificationSettingsDto(
                settingsService.getOrCreateNotificationSettings(admin.tenantId())));
    }

    @PutMapping("/notifications")
    public ResponseEntity<?> updateNotificationSettings(@RequestBody Map<String, Object> body, Authentication auth) {
        AuthPrincipal admin = requireAdmin(auth);
        return ResponseEntity.ok(settingsService.toNotificationSettingsDto(
                settingsService.updateNotificationSettings(admin.tenantId(), body, admin.subjectCode())));
    }

    @PostMapping("/notifications/test-email")
    public ResponseEntity<?> sendTestEmail(@RequestBody Map<String, String> body, Authentication auth) {
        AuthPrincipal admin = requireAdmin(auth);
        String to = body.get("toEmail");
        if (to == null || to.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Recipient email address is required.");
        }
        var res = emailDispatchService.sendEmail(
                admin.tenantId(),
                to,
                "OTMS Email Configuration Test",
                "<p>Hello,</p><p>Your OTMS organizational email notification configuration for tenant <strong>"
                        + admin.tenantId() + "</strong> is working correctly.</p>",
                true
        );
        return ResponseEntity.ok(Map.of(
                "sent", res.sent(),
                "status", res.status(),
                "message", res.sent() ? "Test email dispatched to " + to : ("Email not sent (" + res.status() + "): " + res.error())
        ));
    }

    @GetMapping("/security")
    public ResponseEntity<?> getSecuritySettings(Authentication auth) {
        AuthPrincipal admin = requireAdmin(auth);
        return ResponseEntity.ok(settingsService.toSecuritySettingsDto(
                settingsService.getOrCreateSecuritySettings(admin.tenantId())));
    }

    @PutMapping("/security")
    public ResponseEntity<?> updateSecuritySettings(@RequestBody Map<String, Object> body, Authentication auth) {
        AuthPrincipal admin = requireAdmin(auth);
        return ResponseEntity.ok(settingsService.toSecuritySettingsDto(
                settingsService.updateSecuritySettings(admin.tenantId(), body, admin.subjectCode())));
    }

    private AuthPrincipal requireAdmin(Authentication auth) {
        if (auth == null || !(auth.getPrincipal() instanceof AuthPrincipal p) || !p.isAdmin()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Admin role required.");
        }
        return p;
    }
}
