package com.otms.employeeportal;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.otms.employeeportal.attendance.PortalAttendanceRepository;
import com.otms.employeeportal.audit.AttendanceAuditLogRepository;
import com.otms.employeeportal.authentication.EmployeeAccount;
import com.otms.employeeportal.authentication.EmployeeAccountRepository;
import com.otms.employeeportal.authentication.EmployeeSessionRepository;
import com.otms.employeeportal.authentication.PasswordResetTokenRepository;
import com.otms.employeeportal.database.OtmsExistingDbService;
import com.otms.employeeportal.database.OtmsExistingDbService.ExistingEmployee;
import com.otms.employeeportal.database.OtmsExistingDbService.ExistingSettings;
import com.otms.employeeportal.employee.EmployeePreferenceRepository;
import com.otms.employeeportal.employee.EmployeeProfileRepository;
import com.otms.employeeportal.leave.LeaveApplicationRepository;
import com.otms.employeeportal.location.EmployeeWorkplaceAssignment;
import com.otms.employeeportal.location.EmployeeWorkplaceAssignmentRepository;
import com.otms.employeeportal.location.GeoService;
import com.otms.employeeportal.location.WorkplaceLocation;
import com.otms.employeeportal.location.WorkplaceLocationRepository;
import com.otms.employeeportal.notification.AdminNotificationRepository;
import com.otms.employeeportal.notification.EmployeeNotificationRepository;
import com.otms.employeeportal.notification.ShiftReminderLogRepository;
import com.otms.employeeportal.notification.ShiftReminderScheduler;
import com.otms.employeeportal.otp.OtpVerificationRepository;
import com.otms.employeeportal.qr.AttendanceQrRedemptionRepository;
import com.otms.employeeportal.qr.AttendanceQrTokenRepository;
import com.otms.employeeportal.qrlogin.QrLoginChallengeRepository;
import com.otms.employeeportal.settings.CompanyNotificationSettingsRepository;
import com.otms.employeeportal.settings.CompanySecuritySettingsRepository;
import com.otms.employeeportal.settings.EmailDispatchService;
import com.otms.employeeportal.shift.CompanyShiftConfigRepository;
import com.otms.employeeportal.shift.EmployeeShiftAssignmentRepository;
import com.otms.employeeportal.shift.WorkShiftRepository;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.bson.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class EmployeePortalSecurityAndIntegrationTests {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private EmployeeAccountRepository accountRepository;
    @Autowired private WorkplaceLocationRepository locationRepository;
    @Autowired private EmployeeWorkplaceAssignmentRepository assignmentRepository;
    @Autowired private PortalAttendanceRepository attendanceRepository;
    @Autowired private LeaveApplicationRepository leaveRepository;
    @Autowired private EmployeeNotificationRepository empNotificationRepository;
    @Autowired private AdminNotificationRepository adminNotificationRepository;
    @Autowired private AttendanceAuditLogRepository auditLogRepository;
    @Autowired private EmployeeSessionRepository sessionRepository;
    @Autowired private PasswordResetTokenRepository resetTokenRepository;
    @Autowired private EmployeeProfileRepository profileRepository;
    @Autowired private EmployeePreferenceRepository preferenceRepository;
    @Autowired private AttendanceQrTokenRepository qrTokenRepository;
    @Autowired private AttendanceQrRedemptionRepository qrRedemptionRepository;
    @Autowired private EmployeeShiftAssignmentRepository shiftAssignmentRepository;
    @Autowired private WorkShiftRepository workShiftRepository;
    @Autowired private CompanyShiftConfigRepository shiftConfigRepository;
    @Autowired private CompanyNotificationSettingsRepository notifSettingsRepository;
    @Autowired private CompanySecuritySettingsRepository secSettingsRepository;
    @Autowired private ShiftReminderLogRepository reminderLogRepository;
    @Autowired private OtpVerificationRepository otpRepository;
    @Autowired private QrLoginChallengeRepository qrLoginChallengeRepository;
    @Autowired private ShiftReminderScheduler shiftReminderScheduler;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private GeoService geoService;

    @MockitoBean private MongoTemplate mongoTemplate;
    @MockitoBean private OtmsExistingDbService existingDbService;
    @MockitoBean private EmailDispatchService emailDispatchService;

    @Value("${app.jwt.secret}")
    private String jwtSecret;

    private String emp1Token;
    private String emp1Refresh;
    private String emp2Token;
    private String adminToken;
    private String superAdminToken;
    private String tenantBetaAdminToken;

    @BeforeEach
    void setup() throws Exception {
        qrLoginChallengeRepository.deleteAll();
        otpRepository.deleteAll();
        reminderLogRepository.deleteAll();
        shiftAssignmentRepository.deleteAll();
        workShiftRepository.deleteAll();
        shiftConfigRepository.deleteAll();
        notifSettingsRepository.deleteAll();
        secSettingsRepository.deleteAll();
        qrRedemptionRepository.deleteAll();
        qrTokenRepository.deleteAll();
        auditLogRepository.deleteAll();
        empNotificationRepository.deleteAll();
        adminNotificationRepository.deleteAll();
        leaveRepository.deleteAll();
        attendanceRepository.deleteAll();
        assignmentRepository.deleteAll();
        sessionRepository.deleteAll();
        resetTokenRepository.deleteAll();
        profileRepository.deleteAll();
        preferenceRepository.deleteAll();
        accountRepository.deleteAll();
        locationRepository.deleteAll();

        ExistingEmployee e1 = new ExistingEmployee("mongo-1", "TNT-DEFAULT", 1, "EMP-1", "Aarav Sharma",
                "aarav@otms.io", "9845011101", "Software Development", "Software Engineer", "active", "2024-03-15");
        ExistingEmployee e2 = new ExistingEmployee("mongo-2", "TNT-DEFAULT", 2, "EMP-2", "Priya Nair",
                "priya@otms.io", "9845011102", "Cybersecurity", "Cybersecurity Analyst", "active", "2024-05-01");

        when(existingDbService.findAllEmployees()).thenReturn(List.of(e1, e2));
        when(existingDbService.findAllEmployeesByTenant("TNT-DEFAULT")).thenReturn(List.of(e1, e2));
        when(existingDbService.findAllEmployeesByTenant("TNT-BETA")).thenReturn(List.of());
        when(existingDbService.findByExternalId("mongo-1")).thenReturn(Optional.of(e1));
        when(existingDbService.findByExternalId("mongo-2")).thenReturn(Optional.of(e2));
        when(existingDbService.findByEmail(any(), eq("aarav@otms.io"))).thenReturn(List.of(e1));
        when(existingDbService.getCompanySettings()).thenReturn(new ExistingSettings("OTMS", "09:30:00", "18:30:00"));
        when(existingDbService.getCompanySettings("TNT-DEFAULT")).thenReturn(new ExistingSettings("OTMS", "09:30:00", "18:30:00"));
        when(existingDbService.getCompanySettings("TNT-BETA")).thenReturn(new ExistingSettings("Beta Corp", "09:00:00", "18:00:00"));
        when(existingDbService.isExistingDbReachable()).thenReturn(true);
        when(existingDbService.isTenantActive("TNT-DEFAULT")).thenReturn(true);
        when(existingDbService.isTenantActive("TNT-BETA")).thenReturn(true);
        when(emailDispatchService.sendEmail(anyString(), anyString(), anyString(), anyString(), anyBoolean()))
                .thenReturn(new EmailDispatchService.DeliveryResult(true, "SENT", null));

        WorkplaceLocation hq = new WorkplaceLocation();
        hq.setTenantId("TNT-DEFAULT");
        hq.setLocationCode("HQ-BLR");
        hq.setName("OTMS Tech Park");
        hq.setAddress("Bengaluru");
        hq.setLatitude(12.9715987);
        hq.setLongitude(77.5945627);
        hq.setRadiusMeters(30.0);
        hq.setMaxAccuracyMeters(100.0);
        hq.setActive(true);
        hq = locationRepository.save(hq);

        EmployeeAccount acc1 = new EmployeeAccount();
        acc1.setTenantId("TNT-DEFAULT");
        acc1.setExternalEmployeeId("mongo-1");
        acc1.setEmployeeCode("EMP-001");
        acc1.setPasswordHash(passwordEncoder.encode("EmpPass@123"));
        acc1.setAccountStatus("ACTIVE");
        acc1 = accountRepository.save(acc1);

        EmployeeAccount acc2 = new EmployeeAccount();
        acc2.setTenantId("TNT-DEFAULT");
        acc2.setExternalEmployeeId("mongo-2");
        acc2.setEmployeeCode("EMP-002");
        acc2.setPasswordHash(passwordEncoder.encode("EmpPass@123"));
        acc2.setAccountStatus("ACTIVE");
        acc2 = accountRepository.save(acc2);

        EmployeeWorkplaceAssignment a1 = new EmployeeWorkplaceAssignment();
        a1.setTenantId("TNT-DEFAULT");
        a1.setSubjectType("EMPLOYEE");
        a1.setSubjectId("EMP-001");
        a1.setExternalEmployeeId("mongo-1");
        a1.setLocation(hq);
        assignmentRepository.save(a1);

        EmployeeWorkplaceAssignment a2 = new EmployeeWorkplaceAssignment();
        a2.setTenantId("TNT-DEFAULT");
        a2.setSubjectType("ADMIN");
        a2.setSubjectId("kishok");
        a2.setExternalEmployeeId("admin-1");
        a2.setLocation(hq);
        assignmentRepository.save(a2);

        JsonNode login1 = loginJson("EMP-001", "EmpPass@123", "TNT-DEFAULT");
        emp1Token = login1.get("accessToken").asText();
        emp1Refresh = login1.get("refreshToken").asText();
        emp2Token = loginJson("EMP-002", "EmpPass@123", "TNT-DEFAULT").get("accessToken").asText();
        adminToken = generateAdminJwt("admin-1", "clientadmin", "Client Admin", "admin", "TNT-DEFAULT");
        superAdminToken = generateAdminJwt("owner-1", "kishok", "Platform Owner", "super_admin", "TNT-DEFAULT");
        tenantBetaAdminToken = generateAdminJwt("admin-beta", "betaadmin", "Beta Admin", "admin", "TNT-BETA");
    }

    @Test
    void gpsCheckInAndCommonCheckOutWithoutGpsEnforceDuplicates() throws Exception {
        // Check-out without check-in fails
        mockMvc.perform(post("/api/employee/attendance/check-out")
                        .header("Authorization", "Bearer " + emp1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("NO_CHECK_IN"));

        // GPS Check-In succeeds within geofence
        mockMvc.perform(post("/api/employee/attendance/check-in")
                        .header("Authorization", "Bearer " + emp1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"latitude\":12.97160,\"longitude\":77.59456,\"accuracyMeters\":15}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.record.gpsVerified").value(true))
                .andExpect(jsonPath("$.record.source").value("GPS"));

        // Duplicate Check-In rejected
        mockMvc.perform(post("/api/employee/attendance/check-in")
                        .header("Authorization", "Bearer " + emp1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"latitude\":12.97160,\"longitude\":77.59456,\"accuracyMeters\":15}"))
                .andExpect(status().isConflict());

        // Common Check-Out succeeds WITHOUT GPS coordinates
        mockMvc.perform(post("/api/employee/attendance/check-out")
                        .header("Authorization", "Bearer " + emp1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.record.checkOutTime").isNotEmpty());

        // Duplicate Check-Out rejected
        mockMvc.perform(post("/api/employee/attendance/check-out")
                        .header("Authorization", "Bearer " + emp1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_CHECK_OUT"));

        double dist = geoService.calculateHaversineDistanceMeters(12.9715987, 77.5945627, 12.97160, 77.59456);
        assertTrue(dist < 5.0);
    }

    @Test
    void dynamicCompanyQrAttendanceEnforcesSecurityAndCommonCheckOut() throws Exception {
        // 1. Beta tenant generates QR -> TNT-DEFAULT employee must be rejected (cross-company)
        MvcResult betaQrRes = mockMvc.perform(post("/api/admin/emp-mgmt/attendance-qr/generate")
                        .header("Authorization", "Bearer " + tenantBetaAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"intervalSeconds\":60}"))
                .andExpect(status().isOk())
                .andReturn();
        String betaQrToken = objectMapper.readTree(betaQrRes.getResponse().getContentAsString()).get("qrToken").asText();

        mockMvc.perform(post("/api/employee/attendance/qr-check-in")
                        .header("Authorization", "Bearer " + emp1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"qrToken\":\"" + betaQrToken + "\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CROSS_COMPANY_QR_REJECTED"));

        // 2. TNT-DEFAULT generates QR #1 then generates QR #2 -> QR #1 must be revoked
        MvcResult qr1Res = mockMvc.perform(post("/api/admin/emp-mgmt/attendance-qr/generate")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"intervalSeconds\":60}"))
                .andExpect(status().isOk())
                .andReturn();
        String qr1 = objectMapper.readTree(qr1Res.getResponse().getContentAsString()).get("qrToken").asText();

        MvcResult qr2Res = mockMvc.perform(post("/api/admin/emp-mgmt/attendance-qr/generate")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"intervalSeconds\":60}"))
                .andExpect(status().isOk())
                .andReturn();
        String qr2 = objectMapper.readTree(qr2Res.getResponse().getContentAsString()).get("qrToken").asText();

        mockMvc.perform(post("/api/employee/attendance/qr-check-in")
                        .header("Authorization", "Bearer " + emp2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"qrToken\":\"" + qr1 + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("QR_REVOKED"));

        // 3. Employee 2 checks in with active QR #2
        mockMvc.perform(post("/api/employee/attendance/qr-check-in")
                        .header("Authorization", "Bearer " + emp2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"qrToken\":\"" + qr2 + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.method").value("QR"))
                .andExpect(jsonPath("$.record.source").value("QR"))
                .andExpect(jsonPath("$.record.verificationStatus").value("QR_VERIFIED"));

        // 4. Reusing QR #2 by Employee 2 is rejected (duplicate check-in / token reuse)
        mockMvc.perform(post("/api/employee/attendance/qr-check-in")
                        .header("Authorization", "Bearer " + emp2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"qrToken\":\"" + qr2 + "\"}"))
                .andExpect(status().isConflict());

        // 5. Common Check-Out updates the QR Check-In record without creating a duplicate
        mockMvc.perform(post("/api/employee/attendance/check-out")
                        .header("Authorization", "Bearer " + emp2Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.record.source").value("QR"))
                .andExpect(jsonPath("$.record.checkOutTime").isNotEmpty());

        assertEquals(1, attendanceRepository.count());

        // 6. Expired Attendance QR rejected
        var key = Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
        String expiredJwt = "OTMS-ATTEND:" + Jwts.builder()
                .id("expired-id")
                .subject("COMPANY_ATTENDANCE_QR")
                .claim("purpose", "ATTENDANCE_QR")
                .claim("tenantId", "TNT-DEFAULT")
                .issuedAt(new Date(System.currentTimeMillis() - 120_000))
                .expiration(new Date(System.currentTimeMillis() - 60_000))
                .signWith(key)
                .compact();

        mockMvc.perform(post("/api/employee/attendance/qr-check-in")
                        .header("Authorization", "Bearer " + emp1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"qrToken\":\"" + expiredJwt + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("QR_EXPIRED"));
    }

    @Test
    void shiftSchedulesAndAutomatedMorningAndNightRemindersRespectTimezoneAndDeduplicate() throws Exception {
        // Configure timezone Asia/Kolkata and all 7 days working so test passes on any weekday
        mockMvc.perform(put("/api/admin/emp-mgmt/shift-config")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"timezone\":\"Asia/Kolkata\",\"workingDays\":[\"MON\",\"TUE\",\"WED\",\"THU\",\"FRI\",\"SAT\",\"SUN\"],\"weeklyOffs\":[]}"))
                .andExpect(status().isOk());

        // List auto-seeded shifts (Morning 09:00-18:00, Afternoon 14:00-23:00, Night 22:00-07:00)
        MvcResult shiftsRes = mockMvc.perform(get("/api/admin/emp-mgmt/shifts")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode shiftsJson = objectMapper.readTree(shiftsRes.getResponse().getContentAsString()).get("shifts");
        long morningId = -1, nightId = -1;
        for (JsonNode s : shiftsJson) {
            if ("Morning".equals(s.get("name").asText())) morningId = s.get("id").asLong();
            if ("Night".equals(s.get("name").asText())) nightId = s.get("id").asLong();
        }
        assertTrue(morningId > 0 && nightId > 0);

        // Assign EMP-001 to Morning, EMP-002 to Night
        mockMvc.perform(post("/api/admin/emp-mgmt/shifts/assign")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"employeeCode\":\"EMP-001\",\"shiftId\":" + morningId + "}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/admin/emp-mgmt/shifts/assign")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"employeeCode\":\"EMP-002\",\"shiftId\":" + nightId + "}"))
                .andExpect(status().isOk());

        // Trigger scheduler at 08:45 IST (15 min before Morning 09:00)
        ZoneId ist = ZoneId.of("Asia/Kolkata");
        Instant t0845 = ZonedDateTime.of(2026, 12, 2, 8, 45, 0, 0, ist).toInstant();
        shiftReminderScheduler.processRemindersAt(t0845);
        // Second call at 08:46 IST must NOT duplicate
        shiftReminderScheduler.processRemindersAt(t0845.plusSeconds(60));

        var emp1Notifs = empNotificationRepository.findByAccountIdOrderByCreatedAtDesc(
                accountRepository.findByTenantIdAndEmployeeCodeIgnoreCase("TNT-DEFAULT", "EMP-001").orElseThrow().getId());
        assertEquals(1, emp1Notifs.size());
        assertTrue(emp1Notifs.get(0).getDescription().contains("shift starts in 15 minutes"));

        // Trigger scheduler at 06:45 IST next day (15 min before Night shift 07:00 end)
        Instant t0645 = ZonedDateTime.of(2026, 12, 3, 6, 45, 0, 0, ist).toInstant();
        shiftReminderScheduler.processRemindersAt(t0645);
        shiftReminderScheduler.processRemindersAt(t0645.plusSeconds(60));

        var emp2Notifs = empNotificationRepository.findByAccountIdOrderByCreatedAtDesc(
                accountRepository.findByTenantIdAndEmployeeCodeIgnoreCase("TNT-DEFAULT", "EMP-002").orElseThrow().getId());
        assertEquals(1, emp2Notifs.size());
        assertTrue(emp2Notifs.get(0).getDescription().contains("shift ends in 15 minutes"));

        // Delivery logs recorded for both PORTAL and EMAIL
        assertTrue(reminderLogRepository.findTop100ByTenantIdOrderBySentAtDesc("TNT-DEFAULT").size() >= 4);
    }

    @Test
    void emailOtpForgotAndChangePasswordEnforceOtpAndRevokeSessions() throws Exception {
        // 1. Request forgot-password OTP -> response must NEVER contain OTP!
        MvcResult reqRes = mockMvc.perform(post("/api/employee/auth/forgot-password/request-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tenantId\":\"TNT-DEFAULT\",\"identifier\":\"aarav@otms.io\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.otpSent").value(true))
                .andReturn();
        String reqBody = reqRes.getResponse().getContentAsString();
        assertFalse(reqBody.contains("otpHash"));

        // Extract 6-digit OTP sent to EmailDispatchService mock
        ArgumentCaptor<String> emailBodyCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailDispatchService, atLeastOnce()).sendEmail(eq("TNT-DEFAULT"), eq("aarav@otms.io"), anyString(), emailBodyCaptor.capture(), eq(true));
        Matcher m = Pattern.compile("(\\d{6})").matcher(emailBodyCaptor.getValue());
        assertTrue(m.find(), "Email body should contain 6-digit OTP");
        String otp = m.group(1);

        // 2. Wrong OTP fails
        mockMvc.perform(post("/api/employee/auth/forgot-password/verify-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tenantId\":\"TNT-DEFAULT\",\"identifier\":\"EMP-001\",\"otp\":\"000000\"}"))
                .andExpect(status().isBadRequest());

        // 3. Resend within cooldown fails with 429
        mockMvc.perform(post("/api/employee/auth/forgot-password/request-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tenantId\":\"TNT-DEFAULT\",\"identifier\":\"EMP-001\"}"))
                .andExpect(status().isTooManyRequests());

        // 4. Correct OTP verifies and issues verificationToken
        MvcResult verRes = mockMvc.perform(post("/api/employee/auth/forgot-password/verify-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tenantId\":\"TNT-DEFAULT\",\"identifier\":\"EMP-001\",\"otp\":\"" + otp + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        String verificationToken = objectMapper.readTree(verRes.getResponse().getContentAsString()).get("verificationToken").asText();

        // 5. Reset password using verificationToken
        mockMvc.perform(post("/api/employee/auth/forgot-password/reset")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tenantId\":\"TNT-DEFAULT\",\"identifier\":\"EMP-001\",\"verificationToken\":\"" + verificationToken + "\",\"newPassword\":\"NewStrong@2026\"}"))
                .andExpect(status().isOk());

        // 6. Reusing verificationToken fails
        mockMvc.perform(post("/api/employee/auth/forgot-password/reset")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tenantId\":\"TNT-DEFAULT\",\"identifier\":\"EMP-001\",\"verificationToken\":\"" + verificationToken + "\",\"newPassword\":\"Another@2026\"}"))
                .andExpect(status().isBadRequest());

        // 7. Old refresh token was revoked upon password reset
        mockMvc.perform(post("/api/employee/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + emp1Refresh + "\"}"))
                .andExpect(status().isUnauthorized());

        // 8. New password works!
        String newToken = loginJson("EMP-001", "NewStrong@2026", "TNT-DEFAULT").get("accessToken").asText();

        // 9. Change password without OTP is rejected
        mockMvc.perform(post("/api/employee/auth/change-password")
                        .header("Authorization", "Bearer " + newToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"NewStrong@2026\",\"newPassword\":\"Changed@2026\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("OTP_REQUIRED"));
    }

    @Test
    void qrWebLoginEnforcesRoleBiometricAndSingleUseSeparationFromAttendance() throws Exception {
        // Mock MongoDB admin user for QR web login approval
        Document adminDoc = new Document()
                .append("_id", "admin-1")
                .append("username", "clientadmin")
                .append("fullName", "Client Admin")
                .append("role", "admin")
                .append("tenantId", "TNT-DEFAULT")
                .append("password", passwordEncoder.encode("Admin@123"));
        when(mongoTemplate.findOne(any(Query.class), eq(Document.class), eq("users"))).thenReturn(adminDoc);
        when(mongoTemplate.findOne(any(Query.class), eq(Document.class), eq("tenants")))
                .thenReturn(new Document("tenantId", "TNT-DEFAULT").append("companyName", "OTMS"));

        // 1. Create EMPLOYEE web login QR
        MvcResult createEmpQr = mockMvc.perform(post("/api/qr-login/create")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"portalType\":\"EMPLOYEE\"}"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode empQrJson = objectMapper.readTree(createEmpQr.getResponse().getContentAsString());
        String empChallengeId = empQrJson.get("challengeId").asText();
        String empPollSecret = empQrJson.get("pollSecret").asText();
        String empQrToken = empQrJson.get("qrToken").asText();

        // Must NEVER work as an attendance QR token!
        mockMvc.perform(post("/api/employee/attendance/qr-check-in")
                        .header("Authorization", "Bearer " + emp1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"qrToken\":\"" + empQrToken + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_QR_PURPOSE"));

        // Admin mobile cannot approve Employee web QR
        mockMvc.perform(post("/api/qr-login/inspect")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"qrToken\":\"" + empQrToken + "\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ROLE_MISMATCH"));

        // Without biometric verification, approval is rejected
        mockMvc.perform(post("/api/qr-login/approve")
                        .header("Authorization", "Bearer " + emp1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"qrToken\":\"" + empQrToken + "\",\"biometricVerified\":false}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("BIOMETRIC_REQUIRED"));

        // Employee mobile inspects and approves with fingerprint
        mockMvc.perform(post("/api/qr-login/inspect")
                        .header("Authorization", "Bearer " + emp1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"qrToken\":\"" + empQrToken + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.portalType").value("EMPLOYEE"));

        mockMvc.perform(post("/api/qr-login/approve")
                        .header("Authorization", "Bearer " + emp1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"qrToken\":\"" + empQrToken + "\",\"biometricVerified\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        // Poll returns APPROVED + employee session once, then CONSUMED
        mockMvc.perform(get("/api/qr-login/status/" + empChallengeId + "?pollSecret=" + empPollSecret))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.session.accessToken").isNotEmpty());

        mockMvc.perform(get("/api/qr-login/status/" + empChallengeId + "?pollSecret=" + empPollSecret))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONSUMED"));

        // Never created any attendance record!
        assertEquals(0, attendanceRepository.count());

        // 2. Admin QR Web Login & Rejection test
        MvcResult createAdmQr = mockMvc.perform(post("/api/qr-login/create")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"portalType\":\"ADMIN\"}"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode admQrJson = objectMapper.readTree(createAdmQr.getResponse().getContentAsString());
        String admQrToken = admQrJson.get("qrToken").asText();

        // Employee mobile cannot approve Admin QR
        mockMvc.perform(post("/api/qr-login/approve")
                        .header("Authorization", "Bearer " + emp1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"qrToken\":\"" + admQrToken + "\",\"biometricVerified\":true}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ROLE_MISMATCH"));

        // Admin mobile approves Admin QR
        mockMvc.perform(post("/api/qr-login/approve")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"qrToken\":\"" + admQrToken + "\",\"biometricVerified\":true}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/qr-login/status/" + admQrJson.get("challengeId").asText() + "?pollSecret=" + admQrJson.get("pollSecret").asText()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.session.token").isNotEmpty());

        // 3. Rejection flow
        MvcResult rejQr = mockMvc.perform(post("/api/qr-login/create")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"portalType\":\"EMPLOYEE\"}"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode rejJson = objectMapper.readTree(rejQr.getResponse().getContentAsString());
        mockMvc.perform(post("/api/qr-login/reject")
                        .header("Authorization", "Bearer " + emp1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"qrToken\":\"" + rejJson.get("qrToken").asText() + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));
    }

    @Test
    void excelAndPdfExportsReturnValidFiles() throws Exception {
        for (String path : List.of(
                "/api/admin/emp-mgmt/exports/monthly-attendance-excel",
                "/api/admin/emp-mgmt/exports/employees-excel",
                "/api/admin/emp-mgmt/exports/late-overtime-excel",
                "/api/admin/emp-mgmt/exports/late-overtime-pdf",
                "/api/admin/emp-mgmt/exports/leaves-excel",
                "/api/admin/emp-mgmt/exports/leaves-pdf",
                "/api/admin/emp-mgmt/exports/attendance-summary-pdf",
                "/api/admin/emp-mgmt/exports/salary-report-pdf"
        )) {
            MvcResult res = mockMvc.perform(get(path).header("Authorization", "Bearer " + adminToken))
                    .andExpect(status().isOk())
                    .andReturn();
            assertTrue(res.getResponse().getContentAsByteArray().length > 100, "Export empty for " + path);
        }
    }

    @Test
    void employeeCannotAccessAdminApisOrAnotherEmployeesLeaveRecord() throws Exception {
        mockMvc.perform(get("/api/admin/emp-mgmt/employees")
                        .header("Authorization", "Bearer " + emp1Token))
                .andExpect(status().isForbidden());

        MvcResult leaveRes = mockMvc.perform(post("/api/employee/leave/apply")
                        .header("Authorization", "Bearer " + emp1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"leaveType\":\"Casual Leave\",\"startDate\":\"2026-12-10\",\"endDate\":\"2026-12-11\",\"reason\":\"Family event\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        long leaveId = objectMapper.readTree(leaveRes.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(get("/api/employee/leave/" + leaveId)
                        .header("Authorization", "Bearer " + emp2Token))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/employee/leave/" + leaveId + "/cancel")
                        .header("Authorization", "Bearer " + emp2Token))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/admin/emp-mgmt/leaves/" + leaveId + "/review")
                        .header("Authorization", "Bearer " + tenantBetaAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APPROVED\",\"remarks\":\"Unauthorized cross-tenant\"}"))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/admin/emp-mgmt/leaves/" + leaveId + "/review")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APPROVED\",\"remarks\":\"Approved by HR\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));
    }

    @Test
    void adminSelfAttendanceUsesSameGeofenceAndManualOverrideRequiresConfirmation() throws Exception {
        mockMvc.perform(post("/api/admin/emp-mgmt/self-attendance/check-in")
                        .header("Authorization", "Bearer " + superAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"latitude\":12.97160,\"longitude\":77.59456,\"accuracyMeters\":12}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.record.subjectType").value("ADMIN"));

        mockMvc.perform(post("/api/admin/emp-mgmt/self-attendance/check-out")
                        .header("Authorization", "Bearer " + superAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"latitude\":12.97600,\"longitude\":77.59456,\"accuracyMeters\":15}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("OUTSIDE_GEOFENCE"));

        mockMvc.perform(post("/api/employee/attendance/check-in")
                        .header("Authorization", "Bearer " + emp1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"latitude\":12.97160,\"longitude\":77.59456,\"accuracyMeters\":12}"))
                .andExpect(status().isOk());

        String today = LocalDate.now(ZoneId.of("Asia/Kolkata")).toString();
        mockMvc.perform(post("/api/admin/emp-mgmt/attendance/manual")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"employeeCode\":\"EMP-001\",\"attendanceDate\":\"" + today + "\",\"status\":\"present\",\"reason\":\"Shift adjustment\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("GPS_OVERRIDE_CONFIRMATION_REQUIRED"));

        mockMvc.perform(post("/api/admin/emp-mgmt/attendance/manual")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"employeeCode\":\"EMP-001\",\"attendanceDate\":\"" + today + "\",\"status\":\"present\",\"reason\":\"Shift adjustment\",\"confirmOverrideGps\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verificationStatus").value("GPS_VERIFIED_ADMIN_MODIFIED"));
    }

    @Test
    void deactivatedEmployeeRejectedAndPlatformHealthRestrictedToSuperAdmin() throws Exception {
        EmployeeAccount acc1 = accountRepository.findByTenantIdAndEmployeeCodeIgnoreCase("TNT-DEFAULT", "EMP-001").orElseThrow();
        acc1.setAccountStatus("DEACTIVATED");
        accountRepository.save(acc1);

        mockMvc.perform(post("/api/employee/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tenantId\":\"TNT-DEFAULT\",\"employeeId\":\"EMP-001\",\"password\":\"EmpPass@123\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_DEACTIVATED"));

        mockMvc.perform(get("/api/employee/me/salary")
                        .header("Authorization", "Bearer " + emp2Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMING_SOON"));

        mockMvc.perform(get("/api/admin/emp-mgmt/platform/system-health")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/admin/emp-mgmt/platform/system-health")
                        .header("Authorization", "Bearer " + superAdminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));

        mockMvc.perform(get("/api/admin/emp-mgmt/employees")
                        .header("Authorization", "Bearer " + tenantBetaAdminToken))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));
    }

    private JsonNode loginJson(String empId, String password, String tenantId) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/employee/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tenantId\":\"" + tenantId + "\",\"employeeId\":\"" + empId + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString());
    }

    private String generateAdminJwt(String userId, String username, String fullName, String role, String tenantId) {
        var key = Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
        return Jwts.builder()
                .subject(username)
                .claims(Map.of("userId", userId, "fullName", fullName, "role", role, "tenantId", tenantId))
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 3600_000))
                .signWith(key)
                .compact();
    }
}
