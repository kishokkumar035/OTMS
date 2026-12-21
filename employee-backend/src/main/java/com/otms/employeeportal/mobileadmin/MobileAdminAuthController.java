package com.otms.employeeportal.mobileadmin;

import com.otms.employeeportal.exception.ApiException;
import com.otms.employeeportal.security.JwtAuthFilter.AuthPrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/mobile/admin/auth")
public class MobileAdminAuthController {

    private final MongoAdminAuthService adminAuthService;

    public MobileAdminAuthController(MongoAdminAuthService adminAuthService) {
        this.adminAuthService = adminAuthService;
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody Map<String, String> body) {
        return ResponseEntity.ok(adminAuthService.login(body.get("username"), body.get("password")));
    }

    @PostMapping("/refresh")
    public ResponseEntity<?> refresh(@RequestBody Map<String, String> body) {
        return ResponseEntity.ok(adminAuthService.refresh(body.get("refreshToken")));
    }

    @PostMapping("/logout")
    public ResponseEntity<?> logout(@RequestBody(required = false) Map<String, String> body, Authentication auth) {
        if (auth == null || !(auth.getPrincipal() instanceof AuthPrincipal p) || !p.isAdmin()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Admin authentication required.");
        }
        String refresh = body != null ? body.get("refreshToken") : null;
        adminAuthService.logout(p.externalId(), refresh);
        return ResponseEntity.ok(Map.of("message", "Admin logged out."));
    }
}
