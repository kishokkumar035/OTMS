package com.otms.employeeportal.export;

import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.otms.employeeportal.adminintegration.AdminIntegrationService;
import com.otms.employeeportal.common.Dtos.AttendanceRecordDto;
import com.otms.employeeportal.common.Dtos.LeaveApplicationDto;
import com.otms.employeeportal.database.OtmsExistingDbService;
import com.otms.employeeportal.database.OtmsExistingDbService.ExistingEmployee;
import com.otms.employeeportal.leave.LeaveService;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class ReportExportService {

    private final AdminIntegrationService adminService;
    private final LeaveService leaveService;
    private final OtmsExistingDbService existingDbService;

    public ReportExportService(
            AdminIntegrationService adminService,
            LeaveService leaveService,
            OtmsExistingDbService existingDbService) {
        this.adminService = adminService;
        this.leaveService = leaveService;
        this.existingDbService = existingDbService;
    }

    public byte[] exportMonthlyAttendanceExcel(String tenantId, int year, int month) {
        YearMonth ym = YearMonth.of(year, month);
        List<AttendanceRecordDto> records = adminService.listAttendance(tenantId, ym.atDay(1), ym.atEndOfMonth(), null, null, null);
        List<ExistingEmployee> employees = existingDbService.findAllEmployeesByTenant(tenantId);
        Map<String, List<AttendanceRecordDto>> byEmp = records.stream()
                .collect(Collectors.groupingBy(AttendanceRecordDto::subjectId));

        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            CellStyle hdrStyle = headerStyle(wb);

            Sheet summary = wb.createSheet("Monthly Summary");
            createRow(summary, 0, hdrStyle, "Employee ID", "Name", "Department", "Present", "Late", "Half Day", "Absent", "Total Worked (hrs)", "Late Mins", "Overtime Mins");
            int r = 1;
            for (ExistingEmployee e : employees) {
                String code = OtmsExistingDbService.formatCanonicalCode(e.employeeNumber());
                if (code == null) code = e.empCode();
                List<AttendanceRecordDto> empRecs = byEmp.getOrDefault(code, List.of());
                long present = empRecs.stream().filter(x -> "present".equalsIgnoreCase(x.status())).count();
                long late = empRecs.stream().filter(x -> "late".equalsIgnoreCase(x.status())).count();
                long half = empRecs.stream().filter(x -> "halfday".equalsIgnoreCase(x.status())).count();
                long absent = empRecs.stream().filter(x -> "absent".equalsIgnoreCase(x.status())).count();
                long workedMins = empRecs.stream().mapToLong(x -> x.totalWorkingMinutes() != null ? x.totalWorkingMinutes() : 0).sum();
                long lateMins = empRecs.stream().mapToLong(x -> x.lateMinutes() != null ? x.lateMinutes() : 0).sum();
                long otMins = empRecs.stream().mapToLong(x -> x.overtimeMinutes() != null ? x.overtimeMinutes() : 0).sum();

                createRow(summary, r++, null, code, e.name(), nvl(e.department()),
                        present, late, half, absent, String.format("%.2f", workedMins / 60.0), lateMins, otMins);
            }
            autoSize(summary, 10);

            Sheet detail = wb.createSheet("Daily Logs");
            createRow(detail, 0, hdrStyle, "Date", "Employee ID", "Name", "Department", "Shift", "Source", "Status", "Check-In", "Check-Out", "Worked Mins", "Late Mins", "Overtime Mins", "Verification");
            r = 1;
            for (AttendanceRecordDto rec : records) {
                createRow(detail, r++, null,
                        rec.attendanceDate(), rec.subjectId(), rec.employeeName(), nvl(rec.department()),
                        nvl(rec.shiftName()), rec.source(), rec.status(),
                        rec.checkInTime() != null ? rec.checkInTime().toString() : "",
                        rec.checkOutTime() != null ? rec.checkOutTime().toString() : "",
                        nvlInt(rec.totalWorkingMinutes()), nvlInt(rec.lateMinutes()), nvlInt(rec.overtimeMinutes()),
                        rec.verificationStatus());
            }
            autoSize(detail, 13);

            wb.write(out);
            return out.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Failed to generate monthly attendance Excel", e);
        }
    }

    public byte[] exportEmployeesExcel(String tenantId) {
        List<Map<String, Object>> unified = adminService.listUnifiedEmployees(tenantId);
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            CellStyle hdrStyle = headerStyle(wb);
            Sheet sheet = wb.createSheet("Employees");
            createRow(sheet, 0, hdrStyle, "OTMS Code", "Portal ID", "Name", "Email", "Phone", "Department", "Designation", "Employment Status", "Portal Status", "Join Date", "Assigned Workplace");
            int r = 1;
            for (Map<String, Object> emp : unified) {
                Object locObj = emp.get("assignedLocation");
                String locName = "";
                if (locObj instanceof com.otms.employeeportal.common.Dtos.WorkplaceLocationDto w) {
                    locName = w.name();
                }
                createRow(sheet, r++, null,
                        nvl(emp.get("canonicalEmpCode")), nvl(emp.get("portalEmployeeId")),
                        nvl(emp.get("name")), nvl(emp.get("email")), nvl(emp.get("phone")),
                        nvl(emp.get("department")), nvl(emp.get("designation")),
                        nvl(emp.get("employmentStatus")), nvl(emp.get("accountStatus")),
                        nvl(emp.get("joinDate")), locName);
            }
            autoSize(sheet, 11);
            wb.write(out);
            return out.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Failed to generate employees Excel", e);
        }
    }

    public byte[] exportLateAndOvertimeExcel(String tenantId, LocalDate start, LocalDate end) {
        List<AttendanceRecordDto> rows = adminService.listAttendance(tenantId, start, end, null, null, null).stream()
                .filter(r -> "late".equalsIgnoreCase(r.status())
                        || (r.lateMinutes() != null && r.lateMinutes() > 0)
                        || (r.overtimeMinutes() != null && r.overtimeMinutes() > 0))
                .toList();

        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            CellStyle hdrStyle = headerStyle(wb);
            Sheet sheet = wb.createSheet("Late & Overtime");
            createRow(sheet, 0, hdrStyle, "Date", "Employee ID", "Employee Name", "Department", "Shift", "Status", "Late (mins)", "Overtime (mins)", "Total Worked (mins)");
            int r = 1;
            for (AttendanceRecordDto rec : rows) {
                createRow(sheet, r++, null,
                        rec.attendanceDate(), rec.subjectId(), rec.employeeName(), nvl(rec.department()),
                        nvl(rec.shiftName()), rec.status(), nvlInt(rec.lateMinutes()), nvlInt(rec.overtimeMinutes()),
                        nvlInt(rec.totalWorkingMinutes()));
            }
            autoSize(sheet, 9);
            wb.write(out);
            return out.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Failed to generate late/overtime Excel", e);
        }
    }

    public byte[] exportLeavesExcel(String tenantId, String status) {
        List<LeaveApplicationDto> leaves = leaveService.getAllLeavesForAdmin(tenantId, status, null);
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            CellStyle hdrStyle = headerStyle(wb);
            Sheet sheet = wb.createSheet("Leave Applications");
            createRow(sheet, 0, hdrStyle, "ID", "Employee ID", "Name", "Department", "Leave Type", "Start Date", "End Date", "Days", "Status", "Reason", "Admin Remarks", "Reviewed By");
            int r = 1;
            for (LeaveApplicationDto l : leaves) {
                createRow(sheet, r++, null,
                        l.id(), l.employeeCode(), l.employeeName(), nvl(l.department()),
                        l.leaveType(), l.startDate(), l.endDate(), l.totalDays(), l.status(),
                        l.reason(), nvl(l.adminRemarks()), nvl(l.reviewedByAdminId()));
            }
            autoSize(sheet, 12);
            wb.write(out);
            return out.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Failed to generate leaves Excel", e);
        }
    }

    public byte[] exportPrintableAttendanceSummaryPdf(String tenantId, LocalDate start, LocalDate end) {
        List<AttendanceRecordDto> records = adminService.listAttendance(tenantId, start, end, null, null, null);
        String companyName = existingDbService.getCompanySettings(tenantId).companyName();
        return buildPdf(
                companyName + " — Printable Attendance Summary",
                "Period: " + start + " to " + end + " | Tenant: " + tenantId + " | Total Records: " + records.size(),
                new String[]{"Date", "Emp ID", "Employee", "Shift", "Source", "Status", "Worked", "Late/OT"},
                records.stream().map(r -> new String[]{
                        String.valueOf(r.attendanceDate()),
                        nvl(r.subjectId()),
                        nvl(r.employeeName()),
                        nvl(r.shiftName()),
                        nvl(r.source()),
                        nvl(r.status()).toUpperCase(),
                        r.totalWorkingMinutes() != null ? (r.totalWorkingMinutes() / 60 + "h " + r.totalWorkingMinutes() % 60 + "m") : "-",
                        "L:" + nvlInt(r.lateMinutes()) + "m / OT:" + nvlInt(r.overtimeMinutes()) + "m"
                }).toList()
        );
    }

    public byte[] exportLateAndOvertimePdf(String tenantId, LocalDate start, LocalDate end) {
        List<AttendanceRecordDto> rows = adminService.listAttendance(tenantId, start, end, null, null, null).stream()
                .filter(r -> "late".equalsIgnoreCase(r.status())
                        || (r.lateMinutes() != null && r.lateMinutes() > 0)
                        || (r.overtimeMinutes() != null && r.overtimeMinutes() > 0))
                .toList();
        String companyName = existingDbService.getCompanySettings(tenantId).companyName();
        return buildPdf(
                companyName + " — Late Arrival & Overtime Report",
                "Period: " + start + " to " + end + " | Matching Entries: " + rows.size(),
                new String[]{"Date", "Emp ID", "Employee", "Department", "Shift", "Status", "Late (m)", "Overtime (m)"},
                rows.stream().map(r -> new String[]{
                        String.valueOf(r.attendanceDate()),
                        nvl(r.subjectId()),
                        nvl(r.employeeName()),
                        nvl(r.department()),
                        nvl(r.shiftName()),
                        nvl(r.status()).toUpperCase(),
                        String.valueOf(nvlInt(r.lateMinutes())),
                        String.valueOf(nvlInt(r.overtimeMinutes()))
                }).toList()
        );
    }

    public byte[] exportLeavesPdf(String tenantId, String status) {
        List<LeaveApplicationDto> leaves = leaveService.getAllLeavesForAdmin(tenantId, status, null);
        String companyName = existingDbService.getCompanySettings(tenantId).companyName();
        return buildPdf(
                companyName + " — Leave Report",
                "Filter: " + (status == null || status.isBlank() ? "ALL" : status) + " | Total Applications: " + leaves.size(),
                new String[]{"Emp ID", "Employee", "Type", "From", "To", "Days", "Status", "Reviewed By"},
                leaves.stream().map(l -> new String[]{
                        nvl(l.employeeCode()),
                        nvl(l.employeeName()),
                        nvl(l.leaveType()),
                        String.valueOf(l.startDate()),
                        String.valueOf(l.endDate()),
                        String.valueOf(l.totalDays()),
                        nvl(l.status()),
                        nvl(l.reviewedByAdminId())
                }).toList()
        );
    }

    public byte[] exportSalaryAttendancePdf(String tenantId, int year, int month) {
        YearMonth ym = YearMonth.of(year, month);
        List<AttendanceRecordDto> records = adminService.listAttendance(tenantId, ym.atDay(1), ym.atEndOfMonth(), null, null, null);
        List<ExistingEmployee> employees = existingDbService.findAllEmployeesByTenant(tenantId);
        Map<String, List<AttendanceRecordDto>> byEmp = records.stream().collect(Collectors.groupingBy(AttendanceRecordDto::subjectId));
        String companyName = existingDbService.getCompanySettings(tenantId).companyName();

        List<String[]> tableRows = new ArrayList<>();
        for (ExistingEmployee e : employees) {
            String code = OtmsExistingDbService.formatCanonicalCode(e.employeeNumber());
            if (code == null) code = e.empCode();
            List<AttendanceRecordDto> empRecs = byEmp.getOrDefault(code, List.of());
            long present = empRecs.stream().filter(x -> "present".equalsIgnoreCase(x.status()) || "late".equalsIgnoreCase(x.status())).count();
            double half = empRecs.stream().filter(x -> "halfday".equalsIgnoreCase(x.status())).count() * 0.5;
            double payableDays = present + half;
            long otMins = empRecs.stream().mapToLong(x -> x.overtimeMinutes() != null ? x.overtimeMinutes() : 0).sum();
            tableRows.add(new String[]{
                    code,
                    nvl(e.name()),
                    nvl(e.department()),
                    String.valueOf(present),
                    String.valueOf(half),
                    String.format("%.1f", payableDays),
                    String.format("%.1f hrs", otMins / 60.0),
                    "Pending Payroll Module"
            });
        }

        return buildPdf(
                companyName + " — Salary & Payable Days Summary (" + ym + ")",
                "Attendance-based payable days report. Note: Statutory payroll deductions (PF/ESI/PT/TDS) module is Coming Soon.",
                new String[]{"Emp ID", "Employee", "Department", "Present/Late", "Half Days", "Payable Days", "Overtime", "Payroll Status"},
                tableRows
        );
    }

    private byte[] buildPdf(String title, String subtitle, String[] headers, List<String[]> rows) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4.rotate(), 28, 28, 32, 28);
            PdfWriter.getInstance(doc, out);
            doc.open();

            Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 15, new Color(15, 23, 42));
            Font subFont = FontFactory.getFont(FontFactory.HELVETICA, 9, new Color(71, 85, 105));
            Font hdrFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8, Color.WHITE);
            Font cellFont = FontFactory.getFont(FontFactory.HELVETICA, 8, new Color(15, 23, 42));

            Paragraph pTitle = new Paragraph(title, titleFont);
            pTitle.setSpacingAfter(4);
            doc.add(pTitle);

            Paragraph pSub = new Paragraph(subtitle, subFont);
            pSub.setSpacingAfter(12);
            doc.add(pSub);

            PdfPTable table = new PdfPTable(headers.length);
            table.setWidthPercentage(100);
            for (String h : headers) {
                PdfPCell cell = new PdfPCell(new Phrase(h, hdrFont));
                cell.setBackgroundColor(new Color(14, 116, 144));
                cell.setPadding(6);
                cell.setHorizontalAlignment(Element.ALIGN_LEFT);
                table.addCell(cell);
            }
            if (rows.isEmpty()) {
                PdfPCell empty = new PdfPCell(new Phrase("No records found for the selected criteria.", cellFont));
                empty.setColspan(headers.length);
                empty.setPadding(12);
                empty.setHorizontalAlignment(Element.ALIGN_CENTER);
                table.addCell(empty);
            } else {
                boolean alt = false;
                for (String[] row : rows) {
                    for (String val : row) {
                        PdfPCell cell = new PdfPCell(new Phrase(val != null ? val : "", cellFont));
                        cell.setPadding(5);
                        if (alt) cell.setBackgroundColor(new Color(241, 245, 249));
                        table.addCell(cell);
                    }
                    alt = !alt;
                }
            }
            doc.add(table);
            doc.close();
            return out.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Failed to generate PDF report", e);
        }
    }

    private CellStyle headerStyle(Workbook wb) {
        CellStyle style = wb.createCellStyle();
        org.apache.poi.ss.usermodel.Font font = wb.createFont();
        font.setBold(true);
        font.setColor(IndexedColors.WHITE.getIndex());
        style.setFont(font);
        style.setFillForegroundColor(IndexedColors.DARK_TEAL.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        return style;
    }

    private void createRow(Sheet sheet, int rowIdx, CellStyle style, Object... vals) {
        Row row = sheet.createRow(rowIdx);
        for (int i = 0; i < vals.length; i++) {
            Cell cell = row.createCell(i);
            Object v = vals[i];
            if (v instanceof Number n) cell.setCellValue(n.doubleValue());
            else cell.setCellValue(v != null ? v.toString() : "");
            if (style != null) cell.setCellStyle(style);
        }
    }

    private void autoSize(Sheet sheet, int cols) {
        for (int i = 0; i < cols; i++) {
            sheet.autoSizeColumn(i);
        }
    }

    private static String nvl(Object v) {
        return v != null ? v.toString() : "";
    }

    private static int nvlInt(Integer v) {
        return v != null ? v : 0;
    }
}
