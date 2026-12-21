package com.otms.attendance.controller;

import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.otms.attendance.model.AttendanceRecord;
import com.otms.attendance.model.Employee;
import com.otms.attendance.repository.AttendanceRepository;
import com.otms.attendance.repository.EmployeeRepository;
import com.otms.attendance.security.JwtAuthFilter.AuthPrincipal;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/reports")
public class ReportController {

    private final AttendanceRepository attendanceRepository;
    private final EmployeeRepository employeeRepository;

    public ReportController(AttendanceRepository attendanceRepository, EmployeeRepository employeeRepository) {
        this.attendanceRepository = attendanceRepository;
        this.employeeRepository = employeeRepository;
    }

    @GetMapping
    public List<Map<String, Object>> getReports(
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate,
            @RequestParam(required = false) String employeeId,
            @RequestParam(required = false) String department,
            Authentication auth) {

        String tenantId = resolveTenant(auth);
        LocalDate today = LocalDate.now();
        String start = (startDate != null && !startDate.isBlank()) ? startDate : today.withDayOfMonth(1).toString();
        String end = (endDate != null && !endDate.isBlank()) ? endDate : today.toString();

        Map<String, Employee> empMap = employeeRepository.findByTenantIdOrderByEmployeeNumberAsc(tenantId).stream()
                .collect(Collectors.toMap(Employee::getId, Function.identity(), (a, b) -> a));

        List<AttendanceRecord> records = (employeeId != null && !employeeId.isBlank())
                ? attendanceRepository.findByTenantIdAndDateBetweenAndEmployeeIdOrderByDateDesc(tenantId, start, end, employeeId)
                : attendanceRepository.findByTenantIdAndDateBetweenOrderByDateDesc(tenantId, start, end);

        return records.stream()
                .map(r -> {
                    Employee e = empMap.get(r.getEmployeeId());
                    if (e == null) return null;
                    if (department != null && !department.isBlank() && !department.equals(e.getDepartment())) return null;
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("id", r.getId());
                    row.put("date", r.getDate());
                    row.put("employeeId", e.getId());
                    row.put("empCode", e.getEmpCode());
                    row.put("name", e.getName());
                    row.put("department", e.getDepartment());
                    row.put("role", e.getRole());
                    row.put("status", r.getStatus());
                    row.put("remarks", r.getRemarks() != null ? r.getRemarks() : "");
                    row.put("checkInTime", r.getCheckInTime());
                    return row;
                })
                .filter(Objects::nonNull)
                .sorted(Comparator.comparing((Map<String, Object> m) -> (String) m.get("date")).reversed()
                        .thenComparing(m -> ((String) m.get("name")).toLowerCase()))
                .toList();
    }

    @GetMapping("/export-csv")
    public ResponseEntity<byte[]> exportCsv(
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate,
            @RequestParam(required = false) String employeeId,
            @RequestParam(required = false) String department,
            Authentication auth) {

        LocalDate today = LocalDate.now();
        String start = (startDate != null && !startDate.isBlank()) ? startDate : today.withDayOfMonth(1).toString();
        String end = (endDate != null && !endDate.isBlank()) ? endDate : today.toString();

        List<Map<String, Object>> rows = getReports(start, end, employeeId, department, auth);
        StringBuilder sb = new StringBuilder();
        sb.append("Date,Employee Name,Department,Role,Status,Remarks\n");
        for (Map<String, Object> row : rows) {
            String status = String.valueOf(row.get("status"));
            String capStatus = status.isEmpty() ? "" : Character.toUpperCase(status.charAt(0)) + status.substring(1);
            sb.append(csvEscape(String.valueOf(row.get("date")))).append(',')
              .append(csvEscape(String.valueOf(row.get("name")))).append(',')
              .append(csvEscape(String.valueOf(row.get("department")))).append(',')
              .append(csvEscape(String.valueOf(row.get("role")))).append(',')
              .append(csvEscape(capStatus)).append(',')
              .append(csvEscape(String.valueOf(row.get("remarks")))).append('\n');
        }
        String filename = "attendance_report_" + start + "_to_" + end + ".csv";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .body(sb.toString().getBytes(StandardCharsets.UTF_8));
    }

    @GetMapping("/export-excel")
    public ResponseEntity<byte[]> exportExcel(
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate,
            @RequestParam(required = false) String employeeId,
            @RequestParam(required = false) String department,
            Authentication auth) {
        LocalDate today = LocalDate.now();
        String start = (startDate != null && !startDate.isBlank()) ? startDate : today.withDayOfMonth(1).toString();
        String end = (endDate != null && !endDate.isBlank()) ? endDate : today.toString();
        List<Map<String, Object>> rows = getReports(start, end, employeeId, department, auth);

        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Attendance Report");
            Row hdr = sheet.createRow(0);
            String[] cols = {"Date", "Emp Code", "Employee Name", "Department", "Role", "Status", "Check-In", "Remarks"};
            for (int i = 0; i < cols.length; i++) hdr.createCell(i).setCellValue(cols[i]);
            int r = 1;
            for (Map<String, Object> row : rows) {
                Row xRow = sheet.createRow(r++);
                xRow.createCell(0).setCellValue(String.valueOf(row.getOrDefault("date", "")));
                xRow.createCell(1).setCellValue(String.valueOf(row.getOrDefault("empCode", "")));
                xRow.createCell(2).setCellValue(String.valueOf(row.getOrDefault("name", "")));
                xRow.createCell(3).setCellValue(String.valueOf(row.getOrDefault("department", "")));
                xRow.createCell(4).setCellValue(String.valueOf(row.getOrDefault("role", "")));
                xRow.createCell(5).setCellValue(String.valueOf(row.getOrDefault("status", "")));
                xRow.createCell(6).setCellValue(row.get("checkInTime") != null ? String.valueOf(row.get("checkInTime")) : "");
                xRow.createCell(7).setCellValue(String.valueOf(row.getOrDefault("remarks", "")));
            }
            for (int i = 0; i < cols.length; i++) sheet.autoSizeColumn(i);
            wb.write(out);
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"attendance_report_" + start + "_to_" + end + ".xlsx\"")
                    .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                    .body(out.toByteArray());
        } catch (Exception e) {
            throw new RuntimeException("Excel export failed", e);
        }
    }

    @GetMapping("/export-pdf")
    public ResponseEntity<byte[]> exportPdf(
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate,
            @RequestParam(required = false) String employeeId,
            @RequestParam(required = false) String department,
            Authentication auth) {
        LocalDate today = LocalDate.now();
        String start = (startDate != null && !startDate.isBlank()) ? startDate : today.withDayOfMonth(1).toString();
        String end = (endDate != null && !endDate.isBlank()) ? endDate : today.toString();
        List<Map<String, Object>> rows = getReports(start, end, employeeId, department, auth);

        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4.rotate(), 28, 28, 30, 28);
            PdfWriter.getInstance(doc, out);
            doc.open();
            doc.add(new Paragraph("OTMS Attendance Summary (" + start + " to " + end + ")",
                    FontFactory.getFont(FontFactory.HELVETICA_BOLD, 14, new Color(15, 23, 42))));
            doc.add(new Paragraph("Total Records: " + rows.size(),
                    FontFactory.getFont(FontFactory.HELVETICA, 9, new Color(71, 85, 105))));
            doc.add(new Paragraph(" "));

            PdfPTable table = new PdfPTable(7);
            table.setWidthPercentage(100);
            String[] hdrs = {"Date", "Emp Code", "Name", "Department", "Status", "Check-In", "Remarks"};
            for (String h : hdrs) {
                PdfPCell c = new PdfPCell(new Phrase(h, FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8, Color.WHITE)));
                c.setBackgroundColor(new Color(14, 116, 144));
                c.setPadding(6);
                table.addCell(c);
            }
            for (Map<String, Object> row : rows) {
                table.addCell(new Phrase(String.valueOf(row.getOrDefault("date", "")), FontFactory.getFont(FontFactory.HELVETICA, 8)));
                table.addCell(new Phrase(String.valueOf(row.getOrDefault("empCode", "")), FontFactory.getFont(FontFactory.HELVETICA, 8)));
                table.addCell(new Phrase(String.valueOf(row.getOrDefault("name", "")), FontFactory.getFont(FontFactory.HELVETICA, 8)));
                table.addCell(new Phrase(String.valueOf(row.getOrDefault("department", "")), FontFactory.getFont(FontFactory.HELVETICA, 8)));
                table.addCell(new Phrase(String.valueOf(row.getOrDefault("status", "")), FontFactory.getFont(FontFactory.HELVETICA, 8)));
                table.addCell(new Phrase(row.get("checkInTime") != null ? String.valueOf(row.get("checkInTime")) : "", FontFactory.getFont(FontFactory.HELVETICA, 8)));
                table.addCell(new Phrase(String.valueOf(row.getOrDefault("remarks", "")), FontFactory.getFont(FontFactory.HELVETICA, 8)));
            }
            if (rows.isEmpty()) {
                PdfPCell empty = new PdfPCell(new Phrase("No records found."));
                empty.setColspan(7);
                empty.setHorizontalAlignment(Element.ALIGN_CENTER);
                empty.setPadding(10);
                table.addCell(empty);
            }
            doc.add(table);
            doc.close();
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"attendance_summary_" + start + "_to_" + end + ".pdf\"")
                    .contentType(MediaType.APPLICATION_PDF)
                    .body(out.toByteArray());
        } catch (Exception e) {
            throw new RuntimeException("PDF export failed", e);
        }
    }

    private String resolveTenant(Authentication auth) {
        if (auth != null && auth.getPrincipal() instanceof AuthPrincipal p && p.tenantId() != null) {
            return p.tenantId();
        }
        return "TNT-DEFAULT";
    }

    private String csvEscape(String value) {
        if (value == null) return "";
        String escaped = value.replace("\"", "\"\"");
        if (escaped.contains(",") || escaped.contains("\"") || escaped.contains("\n")) return "\"" + escaped + "\"";
        return escaped;
    }
}
