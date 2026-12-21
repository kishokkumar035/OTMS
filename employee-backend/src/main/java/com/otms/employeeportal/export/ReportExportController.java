package com.otms.employeeportal.export;

import com.otms.employeeportal.exception.ApiException;
import com.otms.employeeportal.security.JwtAuthFilter.AuthPrincipal;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/admin/emp-mgmt/exports")
public class ReportExportController {

    private static final MediaType XLSX_MEDIA_TYPE =
            MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final ReportExportService exportService;

    public ReportExportController(ReportExportService exportService) {
        this.exportService = exportService;
    }

    @GetMapping("/monthly-attendance-excel")
    public ResponseEntity<byte[]> monthlyAttendanceExcel(
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month,
            Authentication auth) {
        AuthPrincipal admin = requireAdmin(auth);
        LocalDate now = LocalDate.now();
        int y = year != null ? year : now.getYear();
        int m = month != null ? month : now.getMonthValue();
        byte[] bytes = exportService.exportMonthlyAttendanceExcel(admin.tenantId(), y, m);
        return attachment(bytes, XLSX_MEDIA_TYPE, String.format("otms_monthly_attendance_%d_%02d.xlsx", y, m));
    }

    @GetMapping("/employees-excel")
    public ResponseEntity<byte[]> employeesExcel(Authentication auth) {
        AuthPrincipal admin = requireAdmin(auth);
        byte[] bytes = exportService.exportEmployeesExcel(admin.tenantId());
        return attachment(bytes, XLSX_MEDIA_TYPE, "otms_employees_" + LocalDate.now() + ".xlsx");
    }

    @GetMapping("/late-overtime-excel")
    public ResponseEntity<byte[]> lateOvertimeExcel(
            @RequestParam(required = false) LocalDate startDate,
            @RequestParam(required = false) LocalDate endDate,
            Authentication auth) {
        AuthPrincipal admin = requireAdmin(auth);
        LocalDate s = startDate != null ? startDate : LocalDate.now().withDayOfMonth(1);
        LocalDate e = endDate != null ? endDate : LocalDate.now();
        return attachment(exportService.exportLateAndOvertimeExcel(admin.tenantId(), s, e), XLSX_MEDIA_TYPE,
                "otms_late_overtime_" + s + "_to_" + e + ".xlsx");
    }

    @GetMapping("/late-overtime-pdf")
    public ResponseEntity<byte[]> lateOvertimePdf(
            @RequestParam(required = false) LocalDate startDate,
            @RequestParam(required = false) LocalDate endDate,
            Authentication auth) {
        AuthPrincipal admin = requireAdmin(auth);
        LocalDate s = startDate != null ? startDate : LocalDate.now().withDayOfMonth(1);
        LocalDate e = endDate != null ? endDate : LocalDate.now();
        return attachment(exportService.exportLateAndOvertimePdf(admin.tenantId(), s, e), MediaType.APPLICATION_PDF,
                "otms_late_overtime_" + s + "_to_" + e + ".pdf");
    }

    @GetMapping("/leaves-excel")
    public ResponseEntity<byte[]> leavesExcel(@RequestParam(required = false) String status, Authentication auth) {
        AuthPrincipal admin = requireAdmin(auth);
        return attachment(exportService.exportLeavesExcel(admin.tenantId(), status), XLSX_MEDIA_TYPE,
                "otms_leaves_" + LocalDate.now() + ".xlsx");
    }

    @GetMapping("/leaves-pdf")
    public ResponseEntity<byte[]> leavesPdf(@RequestParam(required = false) String status, Authentication auth) {
        AuthPrincipal admin = requireAdmin(auth);
        return attachment(exportService.exportLeavesPdf(admin.tenantId(), status), MediaType.APPLICATION_PDF,
                "otms_leaves_" + LocalDate.now() + ".pdf");
    }

    @GetMapping("/attendance-summary-pdf")
    public ResponseEntity<byte[]> attendanceSummaryPdf(
            @RequestParam(required = false) LocalDate startDate,
            @RequestParam(required = false) LocalDate endDate,
            Authentication auth) {
        AuthPrincipal admin = requireAdmin(auth);
        LocalDate s = startDate != null ? startDate : LocalDate.now().withDayOfMonth(1);
        LocalDate e = endDate != null ? endDate : LocalDate.now();
        return attachment(exportService.exportPrintableAttendanceSummaryPdf(admin.tenantId(), s, e), MediaType.APPLICATION_PDF,
                "otms_attendance_summary_" + s + "_to_" + e + ".pdf");
    }

    @GetMapping("/salary-report-pdf")
    public ResponseEntity<byte[]> salaryReportPdf(
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month,
            Authentication auth) {
        AuthPrincipal admin = requireAdmin(auth);
        LocalDate now = LocalDate.now();
        int y = year != null ? year : now.getYear();
        int m = month != null ? month : now.getMonthValue();
        return attachment(exportService.exportSalaryAttendancePdf(admin.tenantId(), y, m), MediaType.APPLICATION_PDF,
                String.format("otms_salary_report_%d_%02d.pdf", y, m));
    }

    private ResponseEntity<byte[]> attachment(byte[] bytes, MediaType type, String filename) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(type)
                .body(bytes);
    }

    private AuthPrincipal requireAdmin(Authentication auth) {
        if (auth == null || !(auth.getPrincipal() instanceof AuthPrincipal p) || !p.isAdmin()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Admin role required.");
        }
        return p;
    }
}
