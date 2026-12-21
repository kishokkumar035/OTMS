package com.otms.employeeportal.employee;

import com.otms.employeeportal.attendance.AttendanceEngineService;
import com.otms.employeeportal.attendance.PortalAttendanceRecord;
import com.otms.employeeportal.attendance.PortalAttendanceRepository;
import com.otms.employeeportal.authentication.EmployeeAccount;
import com.otms.employeeportal.authentication.EmployeeAccountRepository;
import com.otms.employeeportal.authentication.EmployeeAuthService;
import com.otms.employeeportal.common.Dtos.*;
import com.otms.employeeportal.database.OtmsExistingDbService;
import com.otms.employeeportal.database.OtmsExistingDbService.ExistingEmployee;
import com.otms.employeeportal.exception.ApiException;
import com.otms.employeeportal.leave.LeaveApplicationRepository;
import com.otms.employeeportal.notification.NotificationService;
import com.otms.employeeportal.settings.CompanyNotificationSettings;
import com.otms.employeeportal.settings.TenantSettingsService;
import com.otms.employeeportal.shift.ShiftService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class EmployeePortalService {

    private final EmployeeAccountRepository accountRepository;
    private final EmployeeProfileRepository profileRepository;
    private final EmployeePreferenceRepository preferenceRepository;
    private final PortalAttendanceRepository attendanceRepository;
    private final LeaveApplicationRepository leaveRepository;
    private final OtmsExistingDbService existingDbService;
    private final EmployeeAuthService authService;
    private final AttendanceEngineService attendanceEngineService;
    private final NotificationService notificationService;
    private final ShiftService shiftService;
    private final TenantSettingsService tenantSettingsService;

    public EmployeePortalService(
            EmployeeAccountRepository accountRepository,
            EmployeeProfileRepository profileRepository,
            EmployeePreferenceRepository preferenceRepository,
            PortalAttendanceRepository attendanceRepository,
            LeaveApplicationRepository leaveRepository,
            OtmsExistingDbService existingDbService,
            EmployeeAuthService authService,
            AttendanceEngineService attendanceEngineService,
            NotificationService notificationService,
            ShiftService shiftService,
            TenantSettingsService tenantSettingsService) {
        this.accountRepository = accountRepository;
        this.profileRepository = profileRepository;
        this.preferenceRepository = preferenceRepository;
        this.attendanceRepository = attendanceRepository;
        this.leaveRepository = leaveRepository;
        this.existingDbService = existingDbService;
        this.authService = authService;
        this.attendanceEngineService = attendanceEngineService;
        this.notificationService = notificationService;
        this.shiftService = shiftService;
        this.tenantSettingsService = tenantSettingsService;
    }

    public Map<String, Object> getDashboard(Long accountId) {
        EmployeeAccount account = requireAccount(accountId);
        ExistingEmployee existing = existingDbService.findByExternalId(account.getExternalEmployeeId()).orElse(null);
        EmployeeUserDto profile = authService.buildEmployeeUserDto(account, existing);

        LocalDate today = LocalDate.now(shiftService.resolveZoneId(account.getTenantId()));
        YearMonth currentMonth = YearMonth.from(today);
        List<PortalAttendanceRecord> monthRecords = attendanceRepository
                .findByTenantIdAndSubjectTypeAndSubjectIdIgnoreCaseAndAttendanceDateBetweenOrderByAttendanceDateDesc(
                        account.getTenantId(), "EMPLOYEE", account.getEmployeeCode(), currentMonth.atDay(1), currentMonth.atEndOfMonth());

        PortalAttendanceRecord todayRecord = attendanceRepository
                .findByTenantIdAndSubjectTypeAndSubjectIdIgnoreCaseAndAttendanceDate(
                        account.getTenantId(), "EMPLOYEE", account.getEmployeeCode(), today)
                .orElseGet(() -> attendanceRepository
                        .findByTenantIdAndSubjectTypeAndSubjectIdIgnoreCaseAndAttendanceDate(
                                account.getTenantId(), "EMPLOYEE", account.getEmployeeCode(), today.minusDays(1))
                        .filter(r -> r.getCheckInTime() != null && r.getCheckOutTime() == null)
                        .orElse(null));

        long presentDays = monthRecords.stream()
                .filter(r -> "present".equalsIgnoreCase(r.getStatus())
                        || "late".equalsIgnoreCase(r.getStatus())
                        || "halfday".equalsIgnoreCase(r.getStatus()))
                .count();
        long absentDays = monthRecords.stream()
                .filter(r -> "absent".equalsIgnoreCase(r.getStatus()))
                .count();
        long approvedLeaves = leaveRepository.countByAccountIdAndStatus(accountId, "APPROVED");
        long pendingLeaves = leaveRepository.countByAccountIdAndStatus(accountId, "PENDING");
        long unreadNotifications = notificationService.countMyUnread(accountId);
        CompanyNotificationSettings notifCfg = tenantSettingsService.getOrCreateNotificationSettings(account.getTenantId());
        Map<String, Object> shiftInfo = shiftService.getEmployeeShiftInfo(
                account.getTenantId(), accountId, notifCfg.getBeforeStartMinutes(), notifCfg.getBeforeEndMinutes());

        List<Map<String, Object>> recentNotifications = notificationService.getMyNotifications(accountId).stream()
                .limit(5)
                .map(n -> Map.<String, Object>of(
                        "id", n.getId(),
                        "title", n.getTitle(),
                        "description", n.getDescription(),
                        "category", n.getCategory(),
                        "read", n.isRead(),
                        "createdAt", n.getCreatedAt().toString()
                ))
                .toList();

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("today", today.toString());
        response.put("employee", profile);
        response.put("todayAttendance", todayRecord != null
                ? attendanceEngineService.toDto(todayRecord, profile.fullName(), profile.department())
                : null);
        response.put("cards", Map.of(
                "todayStatus", todayRecord != null ? todayRecord.getStatus() : "NOT_MARKED",
                "checkInTime", todayRecord != null && todayRecord.getCheckInTime() != null ? todayRecord.getCheckInTime().toString() : "",
                "checkOutTime", todayRecord != null && todayRecord.getCheckOutTime() != null ? todayRecord.getCheckOutTime().toString() : "",
                "totalPresentDays", presentDays,
                "totalAbsentDays", absentDays,
                "approvedLeaves", approvedLeaves,
                "pendingLeaveRequests", pendingLeaves
        ));
        response.put("unreadNotifications", unreadNotifications);
        response.put("shiftInfo", shiftInfo);
        response.put("recentNotifications", recentNotifications);
        return response;
    }

    public Map<String, Object> getShiftDetails(Long accountId) {
        EmployeeAccount account = requireAccount(accountId);
        CompanyNotificationSettings notifCfg = tenantSettingsService.getOrCreateNotificationSettings(account.getTenantId());
        return shiftService.getEmployeeShiftInfo(
                account.getTenantId(), accountId, notifCfg.getBeforeStartMinutes(), notifCfg.getBeforeEndMinutes());
    }

    public Map<String, Object> getFullProfile(Long accountId) {
        EmployeeAccount account = requireAccount(accountId);
        authService.ensureProfileAndPrefs(account);
        ExistingEmployee existing = existingDbService.findByExternalId(account.getExternalEmployeeId()).orElse(null);
        EmployeeUserDto core = authService.buildEmployeeUserDto(account, existing);
        EmployeeProfile personal = profileRepository.findByAccountId(accountId).orElseGet(EmployeeProfile::new);
        EmployeePreference prefs = preferenceRepository.findByAccountId(accountId).orElseGet(EmployeePreference::new);

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("employee", core);
        res.put("personal", Map.of(
                "personalEmail", personal.getPersonalEmail() != null ? personal.getPersonalEmail() : "",
                "personalPhone", personal.getPersonalPhone() != null ? personal.getPersonalPhone() : "",
                "emergencyContactName", personal.getEmergencyContactName() != null ? personal.getEmergencyContactName() : "",
                "emergencyContactPhone", personal.getEmergencyContactPhone() != null ? personal.getEmergencyContactPhone() : "",
                "addressLine", personal.getAddressLine() != null ? personal.getAddressLine() : "",
                "bio", personal.getBio() != null ? personal.getBio() : ""
        ));
        res.put("preferences", Map.of(
                "theme", prefs.getTheme(),
                "emailNotifications", prefs.isEmailNotifications(),
                "portalNotifications", prefs.isPortalNotifications()
        ));
        return res;
    }

    @Transactional
    public Map<String, Object> updatePersonalProfile(Long accountId, UpdatePersonalProfileRequest req) {
        EmployeeAccount account = requireAccount(accountId);
        authService.ensureProfileAndPrefs(account);

        EmployeeProfile personal = profileRepository.findByAccountId(accountId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Profile not found."));
        personal.setPersonalEmail(req.personalEmail() != null ? req.personalEmail().trim() : personal.getPersonalEmail());
        personal.setPersonalPhone(req.personalPhone() != null ? req.personalPhone().trim() : personal.getPersonalPhone());
        personal.setEmergencyContactName(req.emergencyContactName() != null ? req.emergencyContactName().trim() : personal.getEmergencyContactName());
        personal.setEmergencyContactPhone(req.emergencyContactPhone() != null ? req.emergencyContactPhone().trim() : personal.getEmergencyContactPhone());
        personal.setAddressLine(req.addressLine() != null ? req.addressLine().trim() : personal.getAddressLine());
        personal.setBio(req.bio() != null ? req.bio().trim() : personal.getBio());
        personal.setUpdatedAt(Instant.now());
        profileRepository.save(personal);

        EmployeePreference prefs = preferenceRepository.findByAccountId(accountId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Preferences not found."));
        if (req.theme() != null && (req.theme().equals("dark") || req.theme().equals("light"))) {
            prefs.setTheme(req.theme());
        }
        if (req.emailNotifications() != null) prefs.setEmailNotifications(req.emailNotifications());
        if (req.portalNotifications() != null) prefs.setPortalNotifications(req.portalNotifications());
        prefs.setUpdatedAt(Instant.now());
        preferenceRepository.save(prefs);

        return getFullProfile(accountId);
    }

    private EmployeeAccount requireAccount(Long accountId) {
        return accountRepository.findById(accountId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Employee account not found."));
    }
}
