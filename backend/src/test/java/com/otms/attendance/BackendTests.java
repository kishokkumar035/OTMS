package com.otms.attendance;

import com.otms.attendance.controller.AttendanceController;
import com.otms.attendance.controller.AuthController;
import com.otms.attendance.controller.DashboardController;
import com.otms.attendance.controller.EmployeeController;
import com.otms.attendance.controller.ReportController;
import com.otms.attendance.dto.Dtos.*;
import com.otms.attendance.model.AdminOtpVerification;
import com.otms.attendance.model.AttendanceRecord;
import com.otms.attendance.model.CompanySettings;
import com.otms.attendance.model.Employee;
import com.otms.attendance.model.Tenant;
import com.otms.attendance.model.User;
import com.otms.attendance.repository.*;
import com.otms.attendance.security.JwtAuthFilter.AuthPrincipal;
import com.otms.attendance.security.JwtService;
import com.otms.attendance.service.AdminOtpService;
import com.mongodb.client.MongoClient;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class BackendTests {

    private Authentication adminAuth(String tenantId, String role) {
        return new UsernamePasswordAuthenticationToken(
                new AuthPrincipal("u1", "admin", "Admin", role, tenantId), null, List.of());
    }

    @Test
    void loginAndPlatformHealthEnforceSuperAdminAndTenantIsolation() {
        UserRepository userRepo = mock(UserRepository.class);
        TenantRepository tenantRepo = mock(TenantRepository.class);
        CompanySettingsRepository settingsRepo = mock(CompanySettingsRepository.class);
        EmployeeRepository empRepo = mock(EmployeeRepository.class);
        AdminRefreshSessionRepository refreshRepo = mock(AdminRefreshSessionRepository.class);
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
        JwtService jwtService = new JwtService("OTMSOfficeTimeManagementSuperSecretKeyForJwtSigning2026UltraSecure!", 60000);

        User clientAdmin = new User("acme_admin", encoder.encode("Strong@123"), "Acme Admin", "admin", "TNT-ACME");
        clientAdmin.setId("u1");
        when(userRepo.findByUsernameIgnoreCase("acme_admin")).thenReturn(Optional.of(clientAdmin));
        Tenant t = new Tenant();
        t.setTenantId("TNT-ACME");
        t.setCompanyName("Acme Corp");
        t.setStatus("ACTIVE");
        when(tenantRepo.findByTenantIdIgnoreCase("TNT-ACME")).thenReturn(Optional.of(t));
        when(refreshRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

        AuthController controller = new AuthController(
                userRepo, tenantRepo, settingsRepo, empRepo, refreshRepo, encoder, jwtService, mock(MongoClient.class));

        var okRes = controller.login(new LoginRequest("acme_admin", "Strong@123"));
        assertEquals(HttpStatus.OK, okRes.getStatusCode());

        var badRes = controller.login(new LoginRequest("acme_admin", "wrongpass"));
        assertEquals(HttpStatus.UNAUTHORIZED, badRes.getStatusCode());

        // Public /api/health returns only {"status":"UP"} without internal DB details
        var pubHealth = controller.publicHealth();
        assertEquals(HttpStatus.OK, pubHealth.getStatusCode());
        assertEquals(Map.of("status", "UP"), pubHealth.getBody());

        // Ordinary client admin is forbidden from /api/platform/system-health
        var forbiddenSys = controller.platformSystemHealth(adminAuth("TNT-ACME", "admin"));
        assertEquals(HttpStatus.FORBIDDEN, forbiddenSys.getStatusCode());
    }

    @Test
    void employeeCreateIncrementsCodeWithinTenantOnly() {
        EmployeeRepository empRepo = mock(EmployeeRepository.class);
        Employee existing = new Employee();
        existing.setId("e1");
        existing.setTenantId("TNT-ACME");
        existing.setEmployeeNumber(5);
        existing.setName("Aarav Sharma");
        existing.setEmail("aarav@acme.io");
        existing.setDepartment("Software Development");
        existing.setStatus("active");

        when(empRepo.findTopByTenantIdOrderByEmployeeNumberDesc("TNT-ACME")).thenReturn(Optional.of(existing));
        when(empRepo.save(any(Employee.class))).thenAnswer(inv -> inv.getArgument(0));
        when(empRepo.findByTenantIdOrderByEmployeeNumberAsc("TNT-ACME")).thenReturn(List.of(existing));

        Authentication auth = adminAuth("TNT-ACME", "admin");
        EmployeeController controller = new EmployeeController(empRepo);
        var created = controller.create(new EmployeeRequest("Priya Nair", "priya@acme.io", "9999999999", "Cybersecurity", "Analyst", "active", "2026-11-28"), auth);
        assertEquals(HttpStatus.CREATED, created.getStatusCode());
        Employee saved = (Employee) created.getBody();
        assertNotNull(saved);
        assertEquals(6, saved.getEmployeeNumber());
        assertEquals("EMP-00006", saved.getEmpCode());
        assertEquals("TNT-ACME", saved.getTenantId());

        var filtered = controller.list("aarav", "Software Development", "active", auth);
        assertEquals(1, filtered.size());
    }

    @Test
    void attendanceRejectsPastDateAndEnforcesKioskPin() {
        EmployeeRepository empRepo = mock(EmployeeRepository.class);
        AttendanceRepository attRepo = mock(AttendanceRepository.class);
        CompanySettingsRepository setRepo = mock(CompanySettingsRepository.class);
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

        AttendanceController controller = new AttendanceController(empRepo, attRepo, setRepo, encoder);
        Authentication auth = adminAuth("TNT-DEFAULT", "admin");

        String yesterday = LocalDate.now().minusDays(1).toString();
        var pastRes = controller.saveBulk(new AttendanceBulkRequest(yesterday, List.of(new AttendanceItemRequest("e1", "present", ""))), auth);
        assertEquals(HttpStatus.BAD_REQUEST, pastRes.getStatusCode());

        CompanySettings cs = new CompanySettings();
        cs.setTenantId("TNT-DEFAULT");
        cs.setKioskPinHash(encoder.encode("4321"));
        when(setRepo.findByTenantId("TNT-DEFAULT")).thenReturn(Optional.of(cs));

        var badPin = controller.verifyKioskPin(new KioskPinVerifyRequest("TNT-DEFAULT", "0000"), null);
        assertEquals(HttpStatus.UNAUTHORIZED, badPin.getStatusCode());
        var okPin = controller.verifyKioskPin(new KioskPinVerifyRequest("TNT-DEFAULT", "4321"), null);
        assertEquals(HttpStatus.OK, okPin.getStatusCode());
    }

    @Test
    void dashboardComputesCountsAndSevenDaySeriesPerTenant() {
        EmployeeRepository empRepo = mock(EmployeeRepository.class);
        AttendanceRepository attRepo = mock(AttendanceRepository.class);

        Employee active = new Employee();
        active.setId("e1");
        active.setTenantId("TNT-DEFAULT");
        active.setStatus("active");
        active.setDepartment("Cybersecurity");

        Employee term = new Employee();
        term.setId("e2");
        term.setTenantId("TNT-DEFAULT");
        term.setStatus("terminated");
        term.setDepartment("Technical Support");

        when(empRepo.findByTenantIdOrderByEmployeeNumberAsc("TNT-DEFAULT")).thenReturn(List.of(active, term));
        AttendanceRecord rec = new AttendanceRecord();
        rec.setEmployeeId("e1");
        rec.setTenantId("TNT-DEFAULT");
        rec.setDate(LocalDate.now().toString());
        rec.setStatus("present");
        when(attRepo.findByTenantIdAndDate("TNT-DEFAULT", LocalDate.now().toString())).thenReturn(List.of(rec));
        when(attRepo.findByTenantIdAndDateBetweenOrderByDateDesc(eq("TNT-DEFAULT"), any(), any())).thenReturn(List.of(rec));

        DashboardController controller = new DashboardController(empRepo, attRepo);
        Map<String, Object> dash = controller.getDashboard(7, adminAuth("TNT-DEFAULT", "admin"));
        assertEquals(2L, dash.get("totalEmployees"));
        List<?> series = (List<?>) dash.get("last7Days");
        assertEquals(7, series.size());
    }

    @Test
    void adminOtpResetAndExcelPdfExportsWork() {
        UserRepository userRepo = mock(UserRepository.class);
        TenantRepository tenantRepo = mock(TenantRepository.class);
        CompanySettingsRepository settingsRepo = mock(CompanySettingsRepository.class);
        EmployeeRepository empRepo = mock(EmployeeRepository.class);
        AttendanceRepository attRepo = mock(AttendanceRepository.class);
        AdminRefreshSessionRepository refreshRepo = mock(AdminRefreshSessionRepository.class);
        AdminOtpVerificationRepository otpRepo = mock(AdminOtpVerificationRepository.class);
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
        JwtService jwtService = new JwtService("OTMSOfficeTimeManagementSuperSecretKeyForJwtSigning2026UltraSecure!", 60000);
        Environment env = mock(Environment.class);

        User admin = new User("acme_admin", encoder.encode("Strong@123"), "Acme Admin", "admin", "TNT-ACME");
        admin.setId("u1");
        admin.setEmail("admin@acme.io");
        when(userRepo.findByUsernameIgnoreCase("acme_admin")).thenReturn(Optional.of(admin));
        when(settingsRepo.findByTenantId("TNT-ACME")).thenReturn(Optional.of(new CompanySettings()));
        when(otpRepo.countByUserIdAndCreatedAtAfter(eq("u1"), any())).thenReturn(0L);
        when(otpRepo.findTopByUserIdAndPurposeAndUsedFalseOrderByCreatedAtDesc(eq("u1"), any())).thenReturn(Optional.empty());
        when(otpRepo.findByUserIdAndPurposeAndUsedFalse(eq("u1"), any())).thenReturn(List.of());
        when(otpRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

        AdminOtpService otpService = new AdminOtpService(
                otpRepo, settingsRepo, encoder, env,
                "OTMSOfficeTimeManagementSuperSecretKeyForJwtSigning2026UltraSecure!");
        AuthController authController = new AuthController(
                userRepo, tenantRepo, settingsRepo, empRepo, refreshRepo, encoder, jwtService, mock(MongoClient.class), otpService);

        var otpRes = authController.requestForgotPasswordOtp(new AdminForgotOtpRequest("acme_admin"));
        assertEquals(HttpStatus.OK, otpRes.getStatusCode());
        @SuppressWarnings("unchecked")
        Map<String, Object> body = (Map<String, Object>) otpRes.getBody();
        assertNotNull(body);
        assertEquals(true, body.get("otpSent"));
        assertFalse(body.containsKey("otp"));

        // Export Excel and PDF from ReportController
        Employee e = new Employee();
        e.setId("e1");
        e.setTenantId("TNT-ACME");
        e.setEmployeeNumber(1);
        e.setName("Aarav");
        e.setDepartment("Engineering");
        e.setRole("Engineer");
        when(empRepo.findByTenantIdOrderByEmployeeNumberAsc("TNT-ACME")).thenReturn(List.of(e));
        AttendanceRecord rec = new AttendanceRecord();
        rec.setId("r1");
        rec.setTenantId("TNT-ACME");
        rec.setEmployeeId("e1");
        rec.setDate(LocalDate.now().toString());
        rec.setStatus("present");
        when(attRepo.findByTenantIdAndDateBetweenOrderByDateDesc(eq("TNT-ACME"), any(), any())).thenReturn(List.of(rec));

        ReportController reportController = new ReportController(attRepo, empRepo);
        var excelRes = reportController.exportExcel(null, null, null, null, adminAuth("TNT-ACME", "admin"));
        assertEquals(HttpStatus.OK, excelRes.getStatusCode());
        assertTrue(excelRes.getBody() != null && excelRes.getBody().length > 100);

        var pdfRes = reportController.exportPdf(null, null, null, null, adminAuth("TNT-ACME", "admin"));
        assertEquals(HttpStatus.OK, pdfRes.getStatusCode());
        assertTrue(pdfRes.getBody() != null && pdfRes.getBody().length > 100);
    }
}
