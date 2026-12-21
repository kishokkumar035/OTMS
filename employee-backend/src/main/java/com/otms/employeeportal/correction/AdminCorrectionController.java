package com.otms.employeeportal.correction;

import com.otms.employeeportal.exception.ApiException;
import com.otms.employeeportal.security.JwtAuthFilter.AuthPrincipal;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/admin/emp-mgmt/corrections")
public class AdminCorrectionController {

    private final CorrectionService correctionService;

    public AdminCorrectionController(CorrectionService correctionService) {
        this.correctionService = correctionService;
    }

    @GetMapping
    public ResponseEntity<List<CorrectionRequestDto>> listRequests(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String employeeCode,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            Authentication auth) {
        AuthPrincipal p = requireAdmin(auth);
        return ResponseEntity.ok(correctionService.adminListRequests(
                p.tenantId(), status, employeeCode, startDate, endDate));
    }

    @GetMapping("/{id}")
    public ResponseEntity<CorrectionRequestDto> getRequest(
            @PathVariable Long id,
            Authentication auth) {
        AuthPrincipal p = requireAdmin(auth);
        return ResponseEntity.ok(correctionService.adminGetRequest(p.tenantId(), id));
    }

    @PostMapping("/{id}/review")
    public ResponseEntity<CorrectionRequestDto> reviewRequest(
            @PathVariable Long id,
            @RequestBody ReviewRequestBody body,
            Authentication auth) {
        AuthPrincipal p = requireAdmin(auth);
        CorrectionRequestDto result = correctionService.adminReviewRequest(
                p.tenantId(),
                id,
                body.decision(),
                body.remarks(),
                body.approvedCheckIn(),
                body.approvedCheckOut(),
                p.subjectCode() != null ? p.subjectCode() : p.externalId()
        );
        return ResponseEntity.ok(result);
    }

    private AuthPrincipal requireAdmin(Authentication auth) {
        if (auth == null || !(auth.getPrincipal() instanceof AuthPrincipal p) || !p.isAdmin()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Admin authentication required.");
        }
        return p;
    }
}
