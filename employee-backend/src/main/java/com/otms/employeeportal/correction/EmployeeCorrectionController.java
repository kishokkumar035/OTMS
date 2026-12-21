package com.otms.employeeportal.correction;

import com.otms.employeeportal.attendance.AttendanceEngineService;
import com.otms.employeeportal.common.Dtos.AttendanceRecordDto;
import com.otms.employeeportal.exception.ApiException;
import com.otms.employeeportal.security.JwtAuthFilter.AuthPrincipal;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/employee/correction")
public class EmployeeCorrectionController {

    private final CorrectionService correctionService;
    private final AttendanceEngineService attendanceEngineService;

    public EmployeeCorrectionController(
            CorrectionService correctionService,
            AttendanceEngineService attendanceEngineService) {
        this.correctionService = correctionService;
        this.attendanceEngineService = attendanceEngineService;
    }

    @PostMapping(value = "/submit", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<CorrectionRequestDto> submitRequest(
            @RequestParam("date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam("reason") String reason,
            @RequestParam(value = "requestedCheckIn", required = false) String requestedCheckIn,
            @RequestParam(value = "requestedCheckOut", required = false) String requestedCheckOut,
            @RequestParam(value = "document", required = false) MultipartFile document,
            Authentication auth) {
        AuthPrincipal p = requireEmployee(auth);
        CorrectionRequestDto dto = correctionService.submitRequest(
                p.accountId(), date, reason, requestedCheckIn, requestedCheckOut, document);
        return ResponseEntity.status(HttpStatus.CREATED).body(dto);
    }

    @GetMapping("/my-requests")
    public ResponseEntity<List<CorrectionRequestDto>> getMyRequests(Authentication auth) {
        AuthPrincipal p = requireEmployee(auth);
        return ResponseEntity.ok(correctionService.getMyRequests(p.accountId()));
    }

    @GetMapping("/date/{date}")
    public ResponseEntity<CorrectionRequestDto> getMyRequestForDate(
            @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            Authentication auth) {
        AuthPrincipal p = requireEmployee(auth);
        return correctionService.getMyRequestForDate(p.accountId(), date)
                .map(ResponseEntity::ok)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
                        "No correction request found for " + date));
    }

    @GetMapping("/attendance-for-date/{date}")
    public ResponseEntity<?> getAttendanceForDate(
            @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            Authentication auth) {
        AuthPrincipal p = requireEmployee(auth);
        // Uses the engine service to look up only the authenticated employee's own record
        AttendanceRecordDto record = attendanceEngineService
                .getHistoryForSubject(p.tenantId(), "EMPLOYEE", p.subjectCode(), p.fullName(), null, date, date)
                .stream().findFirst().orElse(null);
        return ResponseEntity.ok(java.util.Map.of("date", date.toString(), "record", record));
    }

    @GetMapping("/{id}/document")
    public ResponseEntity<byte[]> downloadDocument(
            @PathVariable Long id,
            Authentication auth) {
        AuthPrincipal p = requireEmployee(auth);
        AttendanceCorrectionRequest req = correctionService.getMyRequestById(p.accountId(), id);
        if (req.getDocumentData() == null || req.getDocumentData().length == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "No document attached to this request.");
        }
        String contentType = req.getDocumentContentType() != null
                ? req.getDocumentContentType()
                : MediaType.APPLICATION_OCTET_STREAM_VALUE;
        String filename = req.getDocumentName() != null ? req.getDocumentName() : "document";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(MediaType.parseMediaType(contentType))
                .body(req.getDocumentData());
    }

    private AuthPrincipal requireEmployee(Authentication auth) {
        if (auth == null || !(auth.getPrincipal() instanceof AuthPrincipal p) || !p.isEmployee()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Employee authentication required.");
        }
        return p;
    }
}
