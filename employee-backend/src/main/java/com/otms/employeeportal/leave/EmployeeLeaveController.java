package com.otms.employeeportal.leave;

import com.otms.employeeportal.common.Dtos.LeaveApplicationDto;
import com.otms.employeeportal.exception.ApiException;
import com.otms.employeeportal.security.JwtAuthFilter.AuthPrincipal;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/employee/leave")
public class EmployeeLeaveController {

    private final LeaveService leaveService;

    public EmployeeLeaveController(LeaveService leaveService) {
        this.leaveService = leaveService;
    }

    @PostMapping(value = "/apply", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<LeaveApplicationDto> applyMultipart(
            @RequestParam("leaveType") String leaveType,
            @RequestParam("startDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam("endDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam("reason") String reason,
            @RequestParam(value = "document", required = false) MultipartFile document,
            Authentication auth) {
        AuthPrincipal p = requireEmployee(auth);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(leaveService.applyLeave(p.accountId(), leaveType, startDate, endDate, reason, document));
    }

    @PostMapping(value = "/apply", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<LeaveApplicationDto> applyJson(
            @RequestBody LeaveJsonRequest req,
            Authentication auth) {
        AuthPrincipal p = requireEmployee(auth);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(leaveService.applyLeave(p.accountId(), req.leaveType(), req.startDate(), req.endDate(), req.reason(), null));
    }

    @GetMapping("/history")
    public ResponseEntity<List<LeaveApplicationDto>> history(Authentication auth) {
        AuthPrincipal p = requireEmployee(auth);
        return ResponseEntity.ok(leaveService.getMyLeaves(p.accountId()));
    }

    @GetMapping("/{id}")
    public ResponseEntity<LeaveApplicationDto> getById(@PathVariable Long id, Authentication auth) {
        AuthPrincipal p = requireEmployee(auth);
        return ResponseEntity.ok(leaveService.getMyLeaveById(p.accountId(), id));
    }

    @PostMapping("/{id}/cancel")
    public ResponseEntity<LeaveApplicationDto> cancel(@PathVariable Long id, Authentication auth) {
        AuthPrincipal p = requireEmployee(auth);
        return ResponseEntity.ok(leaveService.cancelMyLeave(p.accountId(), id));
    }

    private AuthPrincipal requireEmployee(Authentication auth) {
        if (auth == null || !(auth.getPrincipal() instanceof AuthPrincipal p) || !p.isEmployee()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Employee authentication required.");
        }
        return p;
    }

    public record LeaveJsonRequest(String leaveType, LocalDate startDate, LocalDate endDate, String reason) {}
}
