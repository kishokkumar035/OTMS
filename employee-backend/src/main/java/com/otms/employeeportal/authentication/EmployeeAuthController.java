package com.otms.employeeportal.authentication;

import com.otms.employeeportal.common.Dtos.*;
import com.otms.employeeportal.database.OtmsExistingDbService;
import com.otms.employeeportal.exception.ApiException;
import com.otms.employeeportal.security.JwtAuthFilter.AuthPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import javax.sql.DataSource;
import java.sql.Connection;
import java.util.Map;

@RestController
@RequestMapping("/api/employee")
public class EmployeeAuthController {

    private final EmployeeAuthService authService;
    private final OtmsExistingDbService existingDbService;
    private final DataSource dataSource;

    public EmployeeAuthController(
            EmployeeAuthService authService,
            OtmsExistingDbService existingDbService,
            DataSource dataSource) {
        this.authService = authService;
        this.existingDbService = existingDbService;
        this.dataSource = dataSource;
    }

    @GetMapping("/health")
    public ResponseEntity<?> health() {
        boolean pgUp = false;
        try (Connection c = dataSource.getConnection()) {
            pgUp = c.isValid(2);
        } catch (Exception ignored) {
            pgUp = false;
        }
        boolean mongoUp = existingDbService.isExistingDbReachable();
        return ResponseEntity.status(pgUp ? HttpStatus.OK : HttpStatus.SERVICE_UNAVAILABLE).body(Map.of(
                "status", pgUp ? "UP" : "DEGRADED",
                "employeeDb", pgUp ? "connected" : "disconnected",
                "existingOtmsDb", mongoUp ? "connected" : "disconnected"
        ));
    }

    @PostMapping("/auth/login")
    public ResponseEntity<LoginResponse> login(
            @Valid @RequestBody EmployeeLoginRequest req,
            HttpServletRequest httpReq) {
        String ip = extractIp(httpReq);
        String ua = httpReq.getHeader("User-Agent");
        return ResponseEntity.ok(authService.login(req, ua, ip));
    }

    @PostMapping("/auth/refresh")
    public ResponseEntity<LoginResponse> refresh(@Valid @RequestBody RefreshTokenRequest req) {
        return ResponseEntity.ok(authService.refresh(req.refreshToken()));
    }

    @PostMapping("/auth/logout")
    public ResponseEntity<?> logout(
            @RequestBody(required = false) Map<String, String> body,
            Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof AuthPrincipal p) || !p.isEmployee()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Authentication required.");
        }
        String refresh = body != null ? body.get("refreshToken") : null;
        authService.logout(p.accountId(), refresh);
        return ResponseEntity.ok(Map.of("message", "Logged out successfully."));
    }

    @PostMapping("/auth/forgot-password")
    public ResponseEntity<?> forgotPassword(@Valid @RequestBody ForgotPasswordRequest req) {
        return ResponseEntity.ok(authService.requestForgotPasswordOtp(req.tenantId(), req.employeeId()));
    }

    @PostMapping("/auth/forgot-password/request-otp")
    public ResponseEntity<?> requestForgotOtp(@Valid @RequestBody OtpPasswordForgotRequest req) {
        return ResponseEntity.ok(authService.requestForgotPasswordOtp(req.tenantId(), req.identifier()));
    }

    @PostMapping("/auth/forgot-password/verify-otp")
    public ResponseEntity<?> verifyForgotOtp(@Valid @RequestBody OtpVerifyRequest req) {
        return ResponseEntity.ok(authService.verifyForgotPasswordOtp(req.tenantId(), req.identifier(), req.otp()));
    }

    @PostMapping("/auth/forgot-password/reset")
    public ResponseEntity<?> resetPasswordWithOtp(@Valid @RequestBody OtpPasswordResetRequest req) {
        authService.resetPasswordWithOtp(req);
        return ResponseEntity.ok(Map.of("message", "Password reset successfully. You can now log in."));
    }

    @PostMapping("/auth/reset-password")
    public ResponseEntity<?> resetPassword(@Valid @RequestBody ResetPasswordRequest req) {
        authService.resetPassword(req);
        return ResponseEntity.ok(Map.of("message", "Password reset successfully. You can now log in."));
    }

    @PostMapping("/auth/change-password/request-otp")
    public ResponseEntity<?> requestChangeOtp(Authentication authentication) {
        AuthPrincipal p = requireEmployee(authentication);
        return ResponseEntity.ok(authService.requestChangePasswordOtp(p.accountId()));
    }

    @PostMapping("/auth/change-password/verify-otp")
    public ResponseEntity<?> verifyChangeOtp(
            @Valid @RequestBody OtpVerifyRequest req,
            Authentication authentication) {
        AuthPrincipal p = requireEmployee(authentication);
        return ResponseEntity.ok(authService.verifyChangePasswordOtp(p.accountId(), req.otp()));
    }

    @PostMapping("/auth/change-password")
    public ResponseEntity<?> changePassword(
            @Valid @RequestBody ChangePasswordRequest req,
            Authentication authentication) {
        AuthPrincipal p = requireEmployee(authentication);
        authService.changeOwnPassword(p.accountId(), req);
        return ResponseEntity.ok(Map.of("message", "Password updated successfully."));
    }

    private AuthPrincipal requireEmployee(Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof AuthPrincipal p) || !p.isEmployee()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Employee authentication required.");
        }
        return p;
    }

    private String extractIp(HttpServletRequest req) {
        String fwd = req.getHeader("X-Forwarded-For");
        return (fwd != null && !fwd.isBlank()) ? fwd.split(",")[0].trim() : req.getRemoteAddr();
    }
}
