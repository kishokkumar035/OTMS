package com.otms.employeeportal.employee;

import com.otms.employeeportal.attendance.AttendanceEngineService;
import com.otms.employeeportal.common.Dtos.UpdatePersonalProfileRequest;
import com.otms.employeeportal.exception.ApiException;
import com.otms.employeeportal.leave.LeaveService;
import com.otms.employeeportal.notification.NotificationService;
import com.otms.employeeportal.security.JwtAuthFilter.AuthPrincipal;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/employee/me")
public class EmployeePortalController {

    private final EmployeePortalService portalService;
    private final AttendanceEngineService attendanceEngineService;
    private final LeaveService leaveService;
    private final NotificationService notificationService;

    public EmployeePortalController(
            EmployeePortalService portalService,
            AttendanceEngineService attendanceEngineService,
            LeaveService leaveService,
            NotificationService notificationService) {
        this.portalService = portalService;
        this.attendanceEngineService = attendanceEngineService;
        this.leaveService = leaveService;
        this.notificationService = notificationService;
    }

    @GetMapping
    public ResponseEntity<?> getProfile(Authentication auth) {
        AuthPrincipal p = requireEmployee(auth);
        return ResponseEntity.ok(portalService.getFullProfile(p.accountId()));
    }

    @PutMapping
    public ResponseEntity<?> updateProfile(
            @Valid @RequestBody UpdatePersonalProfileRequest req,
            Authentication auth) {
        AuthPrincipal p = requireEmployee(auth);
        return ResponseEntity.ok(portalService.updatePersonalProfile(p.accountId(), req));
    }

    @GetMapping("/dashboard")
    public ResponseEntity<?> getDashboard(Authentication auth) {
        AuthPrincipal p = requireEmployee(auth);
        return ResponseEntity.ok(portalService.getDashboard(p.accountId()));
    }

    @GetMapping("/shift")
    public ResponseEntity<?> getMyShift(Authentication auth) {
        AuthPrincipal p = requireEmployee(auth);
        return ResponseEntity.ok(portalService.getShiftDetails(p.accountId()));
    }

    @GetMapping("/attendance")
    public ResponseEntity<?> getMyAttendance(
            @RequestParam(required = false) LocalDate startDate,
            @RequestParam(required = false) LocalDate endDate,
            Authentication auth) {
        AuthPrincipal p = requireEmployee(auth);
        return ResponseEntity.ok(attendanceEngineService.getHistoryForSubject(
                p.tenantId(), "EMPLOYEE", p.subjectCode(), p.fullName(), null, startDate, endDate));
    }

    @GetMapping("/leave")
    public ResponseEntity<?> getMyLeave(Authentication auth) {
        AuthPrincipal p = requireEmployee(auth);
        return ResponseEntity.ok(leaveService.getMyLeaves(p.accountId()));
    }

    @GetMapping("/notifications")
    public ResponseEntity<?> getMyNotifications(Authentication auth) {
        AuthPrincipal p = requireEmployee(auth);
        return ResponseEntity.ok(notificationService.getMyNotifications(p.accountId()));
    }

    @GetMapping("/salary")
    public ResponseEntity<?> getSalaryComingSoon(Authentication auth) {
        AuthPrincipal p = requireEmployee(auth);
        return ResponseEntity.ok(Map.of(
                "employeeCode", p.subjectCode(),
                "status", "COMING_SOON",
                "message", "Your salary and payment information will be available here soon.",
                "placeholders", List.of(
                        Map.of("key", "monthly_salary", "title", "Monthly Salary", "status", "Coming Soon"),
                        Map.of("key", "salary_slip", "title", "Salary Slip", "status", "Coming Soon"),
                        Map.of("key", "payment_history", "title", "Payment History", "status", "Coming Soon"),
                        Map.of("key", "next_payment_date", "title", "Next Payment Date", "status", "Coming Soon")
                )
        ));
    }

    private AuthPrincipal requireEmployee(Authentication auth) {
        if (auth == null || !(auth.getPrincipal() instanceof AuthPrincipal p) || !p.isEmployee()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Employee authentication required.");
        }
        return p;
    }
}
