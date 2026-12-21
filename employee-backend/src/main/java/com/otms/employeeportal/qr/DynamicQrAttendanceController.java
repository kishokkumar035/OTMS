package com.otms.employeeportal.qr;

import com.otms.employeeportal.exception.ApiException;
import com.otms.employeeportal.security.JwtAuthFilter.AuthPrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/admin/emp-mgmt/attendance-qr")
public class DynamicQrAttendanceController {

    private final DynamicQrAttendanceService qrService;

    public DynamicQrAttendanceController(DynamicQrAttendanceService qrService) {
        this.qrService = qrService;
    }

    @PostMapping("/generate")
    public ResponseEntity<?> generate(
            @RequestBody(required = false) Map<String, Object> body,
            Authentication auth) {
        AuthPrincipal admin = requireAdmin(auth);
        Long locationId = body != null && body.get("locationId") instanceof Number n ? n.longValue() : null;
        Integer intervalSeconds = body != null && body.get("intervalSeconds") instanceof Number n ? n.intValue() : null;
        return ResponseEntity.ok(qrService.generateFreshQr(admin.tenantId(), locationId, intervalSeconds, admin.subjectCode()));
    }

    @PostMapping("/revoke")
    public ResponseEntity<?> revoke(Authentication auth) {
        AuthPrincipal admin = requireAdmin(auth);
        qrService.revokeActiveTokens(admin.tenantId(), admin.subjectCode());
        return ResponseEntity.ok(Map.of("message", "Active attendance QR tokens revoked."));
    }

    @GetMapping("/activity")
    public ResponseEntity<?> activity(Authentication auth) {
        AuthPrincipal admin = requireAdmin(auth);
        return ResponseEntity.ok(qrService.getActivity(admin.tenantId()));
    }

    private AuthPrincipal requireAdmin(Authentication auth) {
        if (auth == null || !(auth.getPrincipal() instanceof AuthPrincipal p) || !p.isAdmin()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Admin role required.");
        }
        return p;
    }
}
