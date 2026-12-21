package com.otms.employeeportal.attendance;

import com.otms.employeeportal.common.Dtos.AttendanceRecordDto;
import com.otms.employeeportal.common.Dtos.CheckOutRequest;
import com.otms.employeeportal.common.Dtos.GpsAttendanceRequest;
import com.otms.employeeportal.common.Dtos.QrCheckInRequest;
import com.otms.employeeportal.exception.ApiException;
import com.otms.employeeportal.security.JwtAuthFilter.AuthPrincipal;
import com.otms.employeeportal.shift.ShiftService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/employee/attendance")
public class EmployeeAttendanceController {

    private final AttendanceEngineService engineService;
    private final ShiftService shiftService;

    public EmployeeAttendanceController(AttendanceEngineService engineService, ShiftService shiftService) {
        this.engineService = engineService;
        this.shiftService = shiftService;
    }

    @PostMapping("/check-in")
    public ResponseEntity<?> checkIn(
            @Valid @RequestBody GpsAttendanceRequest req,
            Authentication auth,
            HttpServletRequest httpReq) {
        AuthPrincipal p = requireEmployee(auth);
        return ResponseEntity.ok(engineService.gpsCheckIn(
                p.tenantId(), "EMPLOYEE", p.subjectCode(), p.externalId(), p.accountId(), p.fullName(), req, extractIp(httpReq)));
    }

    @PostMapping("/qr-check-in")
    public ResponseEntity<?> qrCheckIn(
            @Valid @RequestBody QrCheckInRequest req,
            Authentication auth,
            HttpServletRequest httpReq) {
        AuthPrincipal p = requireEmployee(auth);
        return ResponseEntity.ok(engineService.qrCheckIn(
                p.tenantId(), p.subjectCode(), p.externalId(), p.accountId(), p.fullName(), req, extractIp(httpReq)));
    }

    @PostMapping("/check-out")
    public ResponseEntity<?> checkOut(
            @RequestBody(required = false) CheckOutRequest req,
            Authentication auth,
            HttpServletRequest httpReq) {
        AuthPrincipal p = requireEmployee(auth);
        return ResponseEntity.ok(engineService.commonCheckOut(
                p.tenantId(), "EMPLOYEE", p.subjectCode(), p.accountId(), p.fullName(), extractIp(httpReq)));
    }

    @GetMapping("/today")
    public ResponseEntity<?> today(Authentication auth) {
        AuthPrincipal p = requireEmployee(auth);
        LocalDate today = LocalDate.now(shiftService.resolveZoneId(p.tenantId()));
        AttendanceRecordDto record = engineService.getTodayForSubject(p.tenantId(), "EMPLOYEE", p.subjectCode(), p.fullName(), null)
                .orElse(null);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("date", today.toString());
        body.put("record", record);
        return ResponseEntity.ok(body);
    }

    @GetMapping("/history")
    public ResponseEntity<?> history(
            @RequestParam(required = false) LocalDate startDate,
            @RequestParam(required = false) LocalDate endDate,
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month,
            Authentication auth) {
        AuthPrincipal p = requireEmployee(auth);
        LocalDate start = startDate;
        LocalDate end = endDate;
        if (year != null && month != null) {
            YearMonth ym = YearMonth.of(year, month);
            start = ym.atDay(1);
            end = ym.atEndOfMonth();
        }
        List<AttendanceRecordDto> records = engineService.getHistoryForSubject(
                p.tenantId(), "EMPLOYEE", p.subjectCode(), p.fullName(), null, start, end);

        long present = records.stream().filter(r -> "present".equalsIgnoreCase(r.status()) || "late".equalsIgnoreCase(r.status())).count();
        long absent = records.stream().filter(r -> "absent".equalsIgnoreCase(r.status())).count();
        long halfday = records.stream().filter(r -> "halfday".equalsIgnoreCase(r.status())).count();
        long gpsVerified = records.stream().filter(AttendanceRecordDto::gpsVerified).count();
        long qrVerified = records.stream().filter(r -> "QR".equalsIgnoreCase(r.source())).count();
        long totalMinutes = records.stream().mapToLong(r -> r.totalWorkingMinutes() != null ? r.totalWorkingMinutes() : 0).sum();

        return ResponseEntity.ok(Map.of(
                "records", records,
                "summary", Map.of(
                        "totalRecords", records.size(),
                        "presentDays", present,
                        "absentDays", absent,
                        "halfDays", halfday,
                        "gpsVerifiedCount", gpsVerified,
                        "qrVerifiedCount", qrVerified,
                        "totalWorkingMinutes", totalMinutes
                )
        ));
    }

    private AuthPrincipal requireEmployee(Authentication auth) {
        if (auth == null || !(auth.getPrincipal() instanceof AuthPrincipal p) || !p.isEmployee()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Employee authentication required.");
        }
        return p;
    }

    private String extractIp(HttpServletRequest req) {
        String fwd = req.getHeader("X-Forwarded-For");
        return (fwd != null && !fwd.isBlank()) ? fwd.split(",")[0].trim() : req.getRemoteAddr();
    }
}
