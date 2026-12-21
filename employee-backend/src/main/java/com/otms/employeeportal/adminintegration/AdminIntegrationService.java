package com.otms.employeeportal.adminintegration;

import com.otms.employeeportal.attendance.AttendanceEngineService;
import com.otms.employeeportal.attendance.PortalAttendanceRecord;
import com.otms.employeeportal.attendance.PortalAttendanceRepository;
import com.otms.employeeportal.audit.AttendanceAuditLog;
import com.otms.employeeportal.audit.AttendanceAuditLogRepository;
import com.otms.employeeportal.audit.AuditService;
import com.otms.employeeportal.authentication.EmployeeAccount;
import com.otms.employeeportal.authentication.EmployeeAccountRepository;
import com.otms.employeeportal.authentication.EmployeeAuthService;
import com.otms.employeeportal.common.Dtos.*;
import com.otms.employeeportal.config.AppProperties;
import com.otms.employeeportal.database.OtmsExistingDbService;
import com.otms.employeeportal.database.OtmsExistingDbService.ExistingEmployee;
import com.otms.employeeportal.exception.ApiException;
import com.otms.employeeportal.location.EmployeeWorkplaceAssignment;
import com.otms.employeeportal.location.EmployeeWorkplaceAssignmentRepository;
import com.otms.employeeportal.location.WorkplaceLocation;
import com.otms.employeeportal.location.WorkplaceLocationRepository;
import com.otms.employeeportal.notification.NotificationService;
import com.otms.employeeportal.settings.EmailDispatchService;
import com.otms.employeeportal.settings.TenantSettingsService;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class AdminIntegrationService {

    private static final Set<String> VALID_ATTENDANCE_STATUSES = Set.of("present", "absent", "permission", "halfday", "late");

    private final OtmsExistingDbService existingDbService;
    private final EmployeeAccountRepository accountRepository;
    private final WorkplaceLocationRepository locationRepository;
    private final EmployeeWorkplaceAssignmentRepository assignmentRepository;
    private final PortalAttendanceRepository attendanceRepository;
    private final AttendanceAuditLogRepository auditLogRepository;
    private final EmployeeAuthService authService;
    private final AttendanceEngineService attendanceEngineService;
    private final AuditService auditService;
    private final NotificationService notificationService;
    private final TenantSettingsService tenantSettingsService;
    private final EmailDispatchService emailDispatchService;
    private final PasswordEncoder passwordEncoder;
    private final AppProperties properties;

    public AdminIntegrationService(
            OtmsExistingDbService existingDbService,
            EmployeeAccountRepository accountRepository,
            WorkplaceLocationRepository locationRepository,
            EmployeeWorkplaceAssignmentRepository assignmentRepository,
            PortalAttendanceRepository attendanceRepository,
            AttendanceAuditLogRepository auditLogRepository,
            EmployeeAuthService authService,
            AttendanceEngineService attendanceEngineService,
            AuditService auditService,
            NotificationService notificationService,
            TenantSettingsService tenantSettingsService,
            EmailDispatchService emailDispatchService,
            PasswordEncoder passwordEncoder,
            AppProperties properties) {
        this.existingDbService = existingDbService;
        this.accountRepository = accountRepository;
        this.locationRepository = locationRepository;
        this.assignmentRepository = assignmentRepository;
        this.attendanceRepository = attendanceRepository;
        this.auditLogRepository = auditLogRepository;
        this.authService = authService;
        this.attendanceEngineService = attendanceEngineService;
        this.auditService = auditService;
        this.notificationService = notificationService;
        this.tenantSettingsService = tenantSettingsService;
        this.emailDispatchService = emailDispatchService;
        this.passwordEncoder = passwordEncoder;
        this.properties = properties;
    }

    public List<Map<String, Object>> listUnifiedEmployees(String tenantId) {
        String tid = OtmsExistingDbService.normalizeTenant(tenantId);
        List<ExistingEmployee> existingList = existingDbService.findAllEmployeesByTenant(tid);
        Map<String, EmployeeAccount> accountByExtId = accountRepository.findByTenantId(tid).stream()
                .collect(Collectors.toMap(EmployeeAccount::getExternalEmployeeId, Function.identity(), (a, b) -> a));
        Map<String, EmployeeWorkplaceAssignment> assignByCode = assignmentRepository
                .findByTenantIdAndSubjectType(tid, "EMPLOYEE").stream()
                .collect(Collectors.toMap(a -> a.getSubjectId().toUpperCase(), Function.identity(), (a, b) -> a));

        List<Map<String, Object>> result = new ArrayList<>();
        for (ExistingEmployee emp : existingList) {
            EmployeeAccount acc = accountByExtId.get(emp.id());
            String codeKey = acc != null ? acc.getEmployeeCode().toUpperCase() : emp.empCode().toUpperCase();
            EmployeeWorkplaceAssignment assign = assignByCode.get(codeKey);
            if (assign == null && emp.employeeNumber() != null) {
                assign = assignByCode.get(String.format("EMP-%05d", emp.employeeNumber()));
            }
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("tenantId", tid);
            row.put("externalEmployeeId", emp.id());
            row.put("employeeNumber", emp.employeeNumber());
            row.put("canonicalEmpCode", emp.empCode());
            row.put("portalEmployeeId", acc != null ? acc.getEmployeeCode() : null);
            row.put("accountId", acc != null ? acc.getId() : null);
            row.put("hasPortalAccount", acc != null);
            row.put("accountStatus", acc != null ? acc.getAccountStatus() : "NOT_PROVISIONED");
            row.put("mustChangePassword", acc != null && acc.isMustChangePassword());
            row.put("lastLoginAt", acc != null ? acc.getLastLoginAt() : null);
            row.put("name", emp.name());
            row.put("email", emp.email());
            row.put("phone", emp.phone());
            row.put("department", emp.department());
            row.put("designation", emp.designation());
            row.put("employmentStatus", emp.status());
            row.put("joinDate", emp.joinDate());
            row.put("assignedLocation", assign != null && assign.getLocation() != null
                    ? authService.toLocationDto(assign.getLocation()) : null);
            result.add(row);
        }
        return result;
    }

    @Transactional
    public Map<String, Object> provisionEmployeeAccount(String tenantId, ProvisionEmployeeAccountRequest req, String adminUsername) {
        String tid = OtmsExistingDbService.normalizeTenant(tenantId);
        authService.validatePasswordStrength(req.initialPassword());

        ExistingEmployee existing = existingDbService.findByExternalId(req.externalEmployeeId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "EXISTING_EMPLOYEE_NOT_FOUND",
                        "Employee not found in existing OTMS database."));

        if (!tid.equalsIgnoreCase(OtmsExistingDbService.normalizeTenant(existing.tenantId()))) {
            throw new ApiException(HttpStatus.FORBIDDEN, "TENANT_MISMATCH",
                    "Employee belongs to a different organization workspace.");
        }

        if (accountRepository.existsByExternalEmployeeId(existing.id())) {
            throw new ApiException(HttpStatus.CONFLICT, "ACCOUNT_EXISTS",
                    "A portal account already exists for " + existing.name() + ".");
        }

        String code = (req.customEmployeeCode() != null && !req.customEmployeeCode().isBlank())
                ? req.customEmployeeCode().trim().toUpperCase()
                : OtmsExistingDbService.formatCanonicalCode(existing.employeeNumber());
        if (code == null || code.isBlank()) {
            code = existing.empCode().toUpperCase();
        }
        if (accountRepository.existsByTenantIdAndEmployeeCodeIgnoreCase(tid, code)) {
            throw new ApiException(HttpStatus.CONFLICT, "EMPLOYEE_ID_TAKEN",
                    "Employee ID '" + code + "' is already assigned in your organization.");
        }

        EmployeeAccount account = new EmployeeAccount();
        account.setTenantId(tid);
        account.setExternalEmployeeId(existing.id());
        account.setEmployeeCode(code);
        account.setPasswordHash(passwordEncoder.encode(req.initialPassword()));
        account.setRole("EMPLOYEE");
        account.setAccountStatus("active".equalsIgnoreCase(existing.status()) ? "ACTIVE" : "DEACTIVATED");
        account.setMustChangePassword(req.mustChangePassword() != null && req.mustChangePassword());
        account.setCreatedByAdmin(adminUsername);
        EmployeeAccount saved = accountRepository.save(account);
        authService.ensureProfileAndPrefs(saved);

        WorkplaceLocation assignedLocation = null;
        if (req.locationId() != null) {
            assignedLocation = assignWorkplace(tid, "EMPLOYEE", saved.getEmployeeCode(), existing.id(), req.locationId(), adminUsername);
        }

        auditService.log(tid, null, "EMPLOYEE", saved.getEmployeeCode(), LocalDate.now(), "ACCOUNT_PROVISIONED",
                null, saved.getAccountStatus(), null, null, null, null,
                "Portal account provisioned by admin", adminUsername, "ADMIN", null, null, null, null, null);

        try {
            var nCfg = tenantSettingsService.getOrCreateNotificationSettings(tid);
            if (nCfg.isEmailEnabled() && nCfg.isRegistrationEmailsEnabled()
                    && existing.email() != null && !existing.email().isBlank()) {
                String companyName = existingDbService.getCompanySettings(tid).companyName();
                emailDispatchService.sendEmail(
                        tid,
                        existing.email().trim(),
                        "[" + companyName + "] Your OTMS Employee Portal Account is Active",
                        "<p>Hello <strong>" + existing.name() + "</strong>,</p>"
                                + "<p>Your OTMS Employee Portal account for <strong>" + companyName + "</strong> has been provisioned.</p>"
                                + "<p><strong>Workspace Tenant ID:</strong> " + tid + "<br/>"
                                + "<strong>Employee ID:</strong> " + saved.getEmployeeCode() + "</p>"
                                + "<p>Please sign in via the OTMS Employee Web Portal or Mobile App using the credentials provided by your administrator.</p>",
                        true
                );
            }
        } catch (Exception ignored) {}

        return Map.of(
                "message", "Employee portal account created for " + existing.name() + " (" + saved.getEmployeeCode() + ")",
                "accountId", saved.getId(),
                "tenantId", tid,
                "employeeCode", saved.getEmployeeCode(),
                "assignedLocation", assignedLocation != null ? authService.toLocationDto(assignedLocation) : Map.of()
        );
    }

    @Transactional
    public Map<String, Object> updateAccountStatus(String tenantId, Long accountId, String status, String adminUsername) {
        String tid = OtmsExistingDbService.normalizeTenant(tenantId);
        EmployeeAccount account = accountRepository.findByIdAndTenantId(accountId, tid)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Account not found."));
        String normalized = status.trim().toUpperCase();
        if (!"ACTIVE".equals(normalized) && !"DEACTIVATED".equals(normalized)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Account status must be ACTIVE or DEACTIVATED.");
        }
        String prev = account.getAccountStatus();
        account.setAccountStatus(normalized);
        account.setUpdatedAt(Instant.now());
        accountRepository.save(account);

        auditService.log(tid, null, "EMPLOYEE", account.getEmployeeCode(), LocalDate.now(), "ACCOUNT_STATUS_CHANGED",
                prev, normalized, null, null, null, null, "Updated via Admin Access Management",
                adminUsername, "ADMIN", null, null, null, null, null);

        return Map.of("accountId", account.getId(), "employeeCode", account.getEmployeeCode(), "accountStatus", normalized);
    }

    @Transactional
    public Map<String, Object> resetEmployeePasswordByAdmin(String tenantId, Long accountId, ResetEmployeePasswordByAdminRequest req, String adminUsername) {
        String tid = OtmsExistingDbService.normalizeTenant(tenantId);
        authService.validatePasswordStrength(req.newPassword());

        EmployeeAccount account = accountRepository.findByIdAndTenantId(accountId, tid)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Account not found."));
        account.setPasswordHash(passwordEncoder.encode(req.newPassword()));
        account.setMustChangePassword(req.mustChangePassword() != null && req.mustChangePassword());
        account.setFailedLoginAttempts(0);
        account.setLockedUntil(null);
        account.setUpdatedAt(Instant.now());
        accountRepository.save(account);

        auditService.log(tid, null, "EMPLOYEE", account.getEmployeeCode(), LocalDate.now(), "PASSWORD_RESET_BY_ADMIN",
                null, null, null, null, null, null, "Password reset by admin",
                adminUsername, "ADMIN", null, null, null, null, null);

        notificationService.notifyEmployee(account.getId(), "Password Reset by Admin",
                "Your portal password was reset by an administrator. Please keep your credentials secure.", "SECURITY");

        return Map.of("message", "Password reset successfully for " + account.getEmployeeCode());
    }

    // --- Location Management ---
    public List<WorkplaceLocationDto> listLocations(String tenantId) {
        String tid = OtmsExistingDbService.normalizeTenant(tenantId);
        return locationRepository.findByTenantIdOrderByNameAsc(tid).stream()
                .map(authService::toLocationDto)
                .toList();
    }

    @Transactional
    public WorkplaceLocationDto createLocation(String tenantId, WorkplaceLocationRequest req) {
        String tid = OtmsExistingDbService.normalizeTenant(tenantId);
        if (locationRepository.findByTenantIdAndLocationCodeIgnoreCase(tid, req.locationCode().trim()).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "Location code already exists in your organization.");
        }
        WorkplaceLocation loc = new WorkplaceLocation();
        loc.setTenantId(tid);
        loc.setLocationCode(req.locationCode().trim().toUpperCase());
        loc.setName(req.name().trim());
        loc.setAddress(req.address() != null ? req.address().trim() : "");
        loc.setLatitude(req.latitude());
        loc.setLongitude(req.longitude());
        loc.setRadiusMeters(req.radiusMeters() != null ? req.radiusMeters() : properties.attendance().defaultRadiusMeters());
        loc.setMaxAccuracyMeters(req.maxAccuracyMeters() != null ? req.maxAccuracyMeters() : properties.attendance().maxGpsAccuracyMeters());
        loc.setActive(req.active() == null || req.active());
        return authService.toLocationDto(locationRepository.save(loc));
    }

    @Transactional
    public WorkplaceLocationDto updateLocation(String tenantId, Long id, WorkplaceLocationRequest req) {
        String tid = OtmsExistingDbService.normalizeTenant(tenantId);
        WorkplaceLocation loc = locationRepository.findByIdAndTenantId(id, tid)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Location not found."));
        loc.setLocationCode(req.locationCode().trim().toUpperCase());
        loc.setName(req.name().trim());
        loc.setAddress(req.address() != null ? req.address().trim() : "");
        loc.setLatitude(req.latitude());
        loc.setLongitude(req.longitude());
        if (req.radiusMeters() != null) loc.setRadiusMeters(req.radiusMeters());
        if (req.maxAccuracyMeters() != null) loc.setMaxAccuracyMeters(req.maxAccuracyMeters());
        if (req.active() != null) loc.setActive(req.active());
        loc.setUpdatedAt(Instant.now());
        return authService.toLocationDto(locationRepository.save(loc));
    }

    @Transactional
    public WorkplaceLocation assignWorkplace(String tenantId, String subjectType, String subjectId, String externalEmployeeId, Long locationId, String adminUsername) {
        String tid = OtmsExistingDbService.normalizeTenant(tenantId);
        WorkplaceLocation loc = locationRepository.findByIdAndTenantId(locationId, tid)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Workplace location not found."));
        String normalizedType = subjectType.trim().toUpperCase();
        String normalizedSubject = subjectId.trim().toUpperCase();

        EmployeeWorkplaceAssignment assignment = assignmentRepository
                .findByTenantIdAndSubjectTypeAndSubjectIdIgnoreCase(tid, normalizedType, normalizedSubject)
                .orElseGet(EmployeeWorkplaceAssignment::new);
        assignment.setTenantId(tid);
        assignment.setSubjectType(normalizedType);
        assignment.setSubjectId(normalizedSubject);
        assignment.setExternalEmployeeId(externalEmployeeId);
        assignment.setLocation(loc);
        assignment.setAssignedByAdminId(adminUsername);
        assignment.setActive(true);
        assignment.setUpdatedAt(Instant.now());
        assignmentRepository.save(assignment);
        return loc;
    }

    public WorkplaceLocationDto getAssignedWorkplace(String tenantId, String subjectType, String subjectId) {
        String tid = OtmsExistingDbService.normalizeTenant(tenantId);
        return assignmentRepository
                .findByTenantIdAndSubjectTypeAndSubjectIdIgnoreCase(tid, subjectType.toUpperCase(), subjectId.toUpperCase())
                .filter(EmployeeWorkplaceAssignment::isActive)
                .map(a -> authService.toLocationDto(a.getLocation()))
                .orElse(null);
    }

    // --- Attendance Management & Manual Correction ---
    public List<AttendanceRecordDto> listAttendance(String tenantId, LocalDate startDate, LocalDate endDate, String employeeCode, String department, String status) {
        String tid = OtmsExistingDbService.normalizeTenant(tenantId);
        LocalDate start = startDate != null ? startDate : LocalDate.now();
        LocalDate end = endDate != null ? endDate : start;

        List<PortalAttendanceRecord> records = attendanceRepository
                .findByTenantIdAndSubjectTypeAndAttendanceDateBetweenOrderByAttendanceDateDescUpdatedAtDesc(tid, "EMPLOYEE", start, end);

        Map<String, ExistingEmployee> empById = attendanceEngineService.existingEmployeesByExternalId(tid);
        Map<String, EmployeeAccount> accByCode = accountRepository.findByTenantId(tid).stream()
                .collect(Collectors.toMap(a -> a.getEmployeeCode().toUpperCase(), Function.identity(), (a, b) -> a));

        return records.stream()
                .map(r -> {
                    ExistingEmployee emp = r.getExternalEmployeeId() != null ? empById.get(r.getExternalEmployeeId()) : null;
                    if (emp == null) {
                        EmployeeAccount acc = accByCode.get(r.getSubjectId().toUpperCase());
                        if (acc != null) emp = empById.get(acc.getExternalEmployeeId());
                    }
                    return attendanceEngineService.toDto(
                            r,
                            emp != null ? emp.name() : r.getSubjectId(),
                            emp != null ? emp.department() : ""
                    );
                })
                .filter(dto -> employeeCode == null || employeeCode.isBlank()
                        || dto.subjectId().equalsIgnoreCase(employeeCode.trim())
                        || (dto.employeeName() != null && dto.employeeName().toLowerCase().contains(employeeCode.trim().toLowerCase())))
                .filter(dto -> department == null || department.isBlank()
                        || department.equalsIgnoreCase(dto.department()))
                .filter(dto -> status == null || status.isBlank()
                        || status.equalsIgnoreCase(dto.status()))
                .toList();
    }

    @Transactional
    public AttendanceRecordDto manualCorrection(String tenantId, ManualAttendanceCorrectionRequest req, String adminUsername, String ipAddress) {
        String tid = OtmsExistingDbService.normalizeTenant(tenantId);
        String normalizedStatus = req.status().trim().toLowerCase();
        if (!VALID_ATTENDANCE_STATUSES.contains(normalizedStatus)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid attendance status.");
        }

        EmployeeAccount account = authService.resolveAccountByLoginId(tid, req.employeeCode())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
                        "No provisioned employee account found for Employee ID: " + req.employeeCode()));

        ExistingEmployee existing = existingDbService.findByExternalId(account.getExternalEmployeeId()).orElse(null);

        PortalAttendanceRecord record = attendanceRepository
                .findByTenantIdAndSubjectTypeAndSubjectIdIgnoreCaseAndAttendanceDate(tid, "EMPLOYEE", account.getEmployeeCode(), req.attendanceDate())
                .orElseGet(PortalAttendanceRecord::new);

        boolean hadGpsVerified = record.getId() != null && record.isGpsVerified();
        if (hadGpsVerified && !Boolean.TRUE.equals(req.confirmOverrideGps())) {
            throw new ApiException(HttpStatus.CONFLICT, "GPS_OVERRIDE_CONFIRMATION_REQUIRED",
                    "This attendance record is GPS-verified. Confirm override explicitly and provide a reason; GPS verification proof will remain audited.");
        }

        String prevStatus = record.getStatus();
        Instant prevIn = record.getCheckInTime();
        Instant prevOut = record.getCheckOutTime();

        Instant nextIn = parseOptionalIso(req.checkInTimeIso(), prevIn);
        Instant nextOut = parseOptionalIso(req.checkOutTimeIso(), prevOut);
        if (nextIn != null && nextOut != null && nextOut.isBefore(nextIn)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Check-out time cannot be earlier than check-in time.");
        }

        record.setTenantId(tid);
        record.setSubjectType("EMPLOYEE");
        record.setSubjectId(account.getEmployeeCode());
        record.setExternalEmployeeId(account.getExternalEmployeeId());
        record.setAttendanceDate(req.attendanceDate());
        record.setStatus(normalizedStatus);
        record.setCheckInTime(nextIn);
        record.setCheckOutTime(nextOut);
        if (nextIn != null && nextOut != null) {
            record.setTotalWorkingMinutes((int) Math.max(0, Duration.between(nextIn, nextOut).toMinutes()));
        }
        if (record.getId() == null) {
            record.setSource("MANUAL");
            record.setVerificationStatus("ADMIN_MANUAL");
        } else {
            record.setSource(hadGpsVerified ? "GPS+MANUAL" : "MANUAL");
            record.setVerificationStatus(hadGpsVerified ? "GPS_VERIFIED_ADMIN_MODIFIED" : "ADMIN_MANUAL");
        }
        record.setManualReason(req.reason().trim());
        record.setModifiedByAdminId(adminUsername);
        record.setModifiedAt(Instant.now());
        record.setUpdatedAt(Instant.now());

        PortalAttendanceRecord saved = attendanceRepository.save(record);

        auditService.log(tid, saved.getId(), "EMPLOYEE", account.getEmployeeCode(), req.attendanceDate(),
                hadGpsVerified ? "MANUAL_OVERRIDE_OF_GPS" : "MANUAL_ATTENDANCE_CORRECTION",
                prevStatus, normalizedStatus, prevIn, nextIn, prevOut, nextOut,
                req.reason().trim(), adminUsername, "ADMIN", null, null, null, null, ipAddress);

        notificationService.notifyEmployee(
                account.getId(),
                "Attendance Updated by Admin",
                String.format("Your attendance for %s was updated to '%s' by Admin (%s). Reason: %s",
                        req.attendanceDate(), normalizedStatus, adminUsername, req.reason().trim()),
                "CORRECTION"
        );

        return attendanceEngineService.toDto(
                saved,
                existing != null ? existing.name() : account.getEmployeeCode(),
                existing != null ? existing.department() : ""
        );
    }

    public List<AttendanceAuditLog> listAuditLogs(String tenantId, String subjectId) {
        String tid = OtmsExistingDbService.normalizeTenant(tenantId);
        if (subjectId != null && !subjectId.isBlank()) {
            return auditLogRepository.findByTenantIdAndSubjectIdIgnoreCaseOrderByCreatedAtDesc(tid, subjectId.trim());
        }
        return auditLogRepository.findTop100ByTenantIdOrderByCreatedAtDesc(tid);
    }

    public List<AttendanceRecordDto> getIndividualEmployeeAttendance(String tenantId, String employeeCode) {
        String tid = OtmsExistingDbService.normalizeTenant(tenantId);
        EmployeeAccount account = authService.resolveAccountByLoginId(tid, employeeCode)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Employee portal account not found."));
        ExistingEmployee existing = existingDbService.findByExternalId(account.getExternalEmployeeId()).orElse(null);
        return attendanceEngineService.getHistoryForSubject(
                tid,
                "EMPLOYEE",
                account.getEmployeeCode(),
                existing != null ? existing.name() : account.getEmployeeCode(),
                existing != null ? existing.department() : "",
                null, null);
    }

    private Instant parseOptionalIso(String raw, Instant fallback) {
        if (raw == null || raw.isBlank()) return fallback;
        try {
            return Instant.parse(raw.trim());
        } catch (Exception e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid timestamp format (expected ISO-8601 UTC timestamp).");
        }
    }
}
