package com.otms.employeeportal.qrlogin;

import com.otms.employeeportal.exception.ApiException;
import com.otms.employeeportal.security.JwtAuthFilter.AuthPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/qr-login")
public class QrLoginController {

    private final QrLoginService qrLoginService;

    public QrLoginController(QrLoginService qrLoginService) {
        this.qrLoginService = qrLoginService;
    }

    @PostMapping("/create")
    public ResponseEntity<?> create(
            @RequestBody Map<String, String> body,
            HttpServletRequest httpReq) {
        String portalType = body != null ? body.get("portalType") : "EMPLOYEE";
        return ResponseEntity.ok(qrLoginService.createChallenge(portalType, extractIp(httpReq), httpReq.getHeader("User-Agent")));
    }

    @GetMapping("/status/{challengeId}")
    public ResponseEntity<?> status(
            @PathVariable String challengeId,
            @RequestParam String pollSecret) {
        return ResponseEntity.ok(qrLoginService.pollStatus(challengeId, pollSecret));
    }

    @PostMapping("/inspect")
    public ResponseEntity<?> inspect(@RequestBody Map<String, String> body, Authentication auth) {
        AuthPrincipal p = requireAnyAuthenticated(auth);
        return ResponseEntity.ok(qrLoginService.inspectForMobile(body != null ? body.get("qrToken") : null, p));
    }

    @PostMapping("/approve")
    public ResponseEntity<?> approve(
            @RequestBody Map<String, Object> body,
            Authentication auth,
            HttpServletRequest httpReq) {
        AuthPrincipal p = requireAnyAuthenticated(auth);
        String qrToken = body != null && body.get("qrToken") != null ? body.get("qrToken").toString() : null;
        boolean biometricVerified = body != null && Boolean.TRUE.equals(body.get("biometricVerified"));
        return ResponseEntity.ok(qrLoginService.approveFromMobile(qrToken, biometricVerified, p, extractIp(httpReq)));
    }

    @PostMapping("/reject")
    public ResponseEntity<?> reject(
            @RequestBody Map<String, String> body,
            Authentication auth,
            HttpServletRequest httpReq) {
        AuthPrincipal p = requireAnyAuthenticated(auth);
        String qrToken = body != null ? body.get("qrToken") : null;
        return ResponseEntity.ok(qrLoginService.rejectFromMobile(qrToken, p, extractIp(httpReq)));
    }

    private AuthPrincipal requireAnyAuthenticated(Authentication auth) {
        if (auth == null || !(auth.getPrincipal() instanceof AuthPrincipal p)) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Mobile authentication required.");
        }
        return p;
    }

    private String extractIp(HttpServletRequest req) {
        String fwd = req.getHeader("X-Forwarded-For");
        return (fwd != null && !fwd.isBlank()) ? fwd.split(",")[0].trim() : req.getRemoteAddr();
    }
}
