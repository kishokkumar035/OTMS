package com.otms.employeeportal.attendance;

import com.otms.employeeportal.audit.AuditService;
import com.otms.employeeportal.authentication.EmployeeAccount;
import com.otms.employeeportal.authentication.EmployeeAccountRepository;
import com.otms.employeeportal.common.Dtos.AttendanceRecordDto;
import com.otms.employeeportal.common.Dtos.GpsAttendanceRequest;
import com.otms.employeeportal.common.Dtos.QrCheckInRequest;
import com.otms.employeeportal.config.AppProperties;
import com.otms.employeeportal.database.OtmsExistingDbService;
import com.otms.employeeportal.database.OtmsExistingDbService.ExistingEmployee;
import com.otms.employeeportal.database.OtmsExistingDbService.ExistingSettings;
import com.otms.employeeportal.employee.EmployeePreference;
import com.otms.employeeportal.employee.EmployeePreferenceRepository;
import com.otms.employeeportal.employee.EmployeeProfile;
import com.otms.employeeportal.employee.EmployeeProfileRepository;
import com.otms.employeeportal.exception.ApiException;
import com.otms.employeeportal.location.EmployeeWorkplaceAssignment;
import com.otms.employeeportal.location.EmployeeWorkplaceAssignmentRepository;
import com.otms.employeeportal.location.GeoService;
import com.otms.employeeportal.location.WorkplaceLocation;
import com.otms.employeeportal.location.WorkplaceLocationRepository;
import com.otms.employeeportal.notification.NotificationService;
import com.otms.employeeportal.qr.DynamicQrAttendanceService;
import com.otms.employeeportal.settings.CompanyNotificationSettings;
import com.otms.employeeportal.settings.EmailDispatchService;
import com.otms.employeeportal.settings.TenantSettingsService;
import com.otms.employeeportal.shift.CompanyShiftConfig;
import com.otms.employeeportal.shift.ShiftService;
import com.otms.employeeportal.shift.WorkShift;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class AttendanceEngineService {

    private final PortalAttendanceRepository attendanceRepository;
    private final EmployeeWorkplaceAssignmentRepository assignmentRepository;
    private final WorkplaceLocationRepository locationRepository;
    private final EmployeeAccountRepository accountRepository;
    private final EmployeeProfileRepository profileRepository;
    private final EmployeePreferenceRepository preferenceRepository;
    private final GeoService geoService;
    private final AuditService auditService;
    private final NotificationService notificationService;
    private final OtmsExistingDbService existingDbService;
    private final ShiftService shiftService;
    private final DynamicQrAttendanceService qrAttendanceService;
    private final TenantSettingsService tenantSettingsService;
    private final EmailDispatchService emailDispatchService;
    private final AppProperties properties;

    public AttendanceEngineService(
            PortalAttendanceRepository attendanceRepository,
            EmployeeWorkplaceAssignmentRepository assignmentRepository,
            WorkplaceLocationRepository locationRepository,
            EmployeeAccountRepository accountRepository,
            EmployeeProfileRepository profileRepository,
            EmployeePreferenceRepository preferenceRepository,
            GeoService geoService,
            AuditService auditService,
            NotificationService notificationService,
            OtmsExistingDbService existingDbService,
            ShiftService shiftService,
            DynamicQrAttendanceService qrAttendanceService,
            TenantSettingsService tenantSettingsService,
            EmailDispatchService emailDispatchService,
            AppProperties properties) {
        this.attendanceRepository = attendanceRepository;
        this.assignmentRepository = assignmentRepository;
        this.locationRepository = locationRepository;
        this.accountRepository = accountRepository;
        this.profileRepository = profileRepository;
        this.preferenceRepository = preferenceRepository;
        this.geoService = geoService;
        this.auditService = auditService;
        this.notificationService = notificationService;
        this.existingDbService = existingDbService;
        this.shiftService = shiftService;
        this.qrAttendanceService = qrAttendanceService;
        this.tenantSettingsService = tenantSettingsService;
        this.emailDispatchService = emailDispatchService;
        this.properties = properties;
    }

    @Transactional(noRollbackFor = ApiException.class)
    public Map<String, Object> gpsCheckIn(
            String tenantId,
            String subjectType,
            String subjectId,
            String externalEmployeeId,
            Long employeeAccountId,
            String displayName,
            GpsAttendanceRequest req,
            String ipAddress) {

        String tid = OtmsExistingDbService.normalizeTenant(tenantId);
        ZoneId zone = shiftService.resolveZoneId(tid);
        LocalDate today = LocalDate.now(zone);
        Optional<PortalAttendanceRecord> existingOpt = attendanceRepository
                .findByTenantIdAndSubjectTypeAndSubjectIdIgnoreCaseAndAttendanceDate(tid, subjectType, subjectId, today);

        if (existingOpt.isPresent() && existingOpt.get().getCheckInTime() != null) {
            throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_CHECK_IN",
                    "You have already checked in today.");
        }

        WorkplaceLocation location = requireAssignedLocation(tid, subjectType, subjectId);
        geoService.validateCoordinates(req.latitude(), req.longitude());

        double maxAccuracy = location.getMaxAccuracyMeters() > 0
                ? location.getMaxAccuracyMeters()
                : properties.attendance().maxGpsAccuracyMeters();

        double distance = geoService.calculateHaversineDistanceMeters(
                req.latitude(), req.longitude(), location.getLatitude(), location.getLongitude());
        double radius = location.getRadiusMeters() > 0
                ? location.getRadiusMeters()
                : properties.attendance().defaultRadiusMeters();

        boolean accuracyPoor = req.accuracyMeters() > maxAccuracy;
        boolean distanceWithinAccuracyCircle = (distance + radius) <= req.accuracyMeters();

        if (accuracyPoor && !distanceWithinAccuracyCircle) {
            recordFailedAttempt(tid, subjectType, subjectId, today, "CHECK_IN_LOW_ACCURACY",
                    String.format("GPS accuracy %.0fm exceeds limit %.0fm and employee is %.1fm from office",
                            req.accuracyMeters(), maxAccuracy, distance),
                    req, distance, displayName, ipAddress);
            throw new ApiException(HttpStatus.BAD_REQUEST, "GPS_ACCURACY_TOO_LOW",
                    String.format("GPS accuracy is %.0fm (limit: %.0fm). Please enable High-Accuracy GPS and retry.",
                            req.accuracyMeters(), maxAccuracy));
        }

        String verificationStatus = accuracyPoor ? "GPS_LOW_ACCURACY" : "GPS_VERIFIED";
        boolean gpsVerified = !accuracyPoor;

        if (distance > radius) {
            recordFailedAttempt(tid, subjectType, subjectId, today, "CHECK_IN_OUTSIDE_GEOFENCE",
                    String.format("Distance %.1fm exceeded %.0fm radius at %s", distance, radius, location.getName()),
                    req, distance, displayName, ipAddress);
            throw new ApiException(HttpStatus.FORBIDDEN, "OUTSIDE_GEOFENCE",
                    String.format("You are %.1fm away from your office (%s). The allowed check-in zone is %.0fm. Please move within the %.0f-metre attendance zone.",
                            distance, location.getName(), radius, radius));
        }

        Instant now = Instant.now();
        ShiftEvaluation eval = evaluateCheckIn(tid, subjectType, subjectId, now, zone);

        PortalAttendanceRecord record = existingOpt.orElseGet(PortalAttendanceRecord::new);
        record.setTenantId(tid);
        record.setSubjectType(subjectType);
        record.setSubjectId(subjectId);
        record.setExternalEmployeeId(externalEmployeeId);
        record.setAttendanceDate(today);
        record.setCheckInTime(now);
        record.setStatus(eval.status());
        record.setGpsVerified(gpsVerified);
        record.setVerificationStatus(verificationStatus);
        record.setCheckInLat(req.latitude());
        record.setCheckInLng(req.longitude());
        record.setCheckInAccuracyM(req.accuracyMeters());
        record.setCheckInDistanceM(distance);
        record.setLocation(location);
        record.setSource("GPS");
        record.setShiftId(eval.shiftId());
        record.setShiftName(eval.shiftName());
        record.setLateMinutes(eval.lateMinutes());
        record.setUpdatedAt(now);

        PortalAttendanceRecord saved = attendanceRepository.save(record);

        auditService.log(tid, saved.getId(), subjectType, subjectId, today, "GPS_CHECK_IN",
                null, eval.status(), null, now, null, null,
                "Verified within " + distance + "m of " + location.getName(),
                subjectId, subjectType, req.latitude(), req.longitude(), req.accuracyMeters(), distance, ipAddress);

        String formattedTime = LocalTime.ofInstant(now, zone).format(DateTimeFormatter.ofPattern("HH:mm:ss"));
        if (employeeAccountId != null) {
            notificationService.notifyEmployee(
                    employeeAccountId,
                    "GPS Check-In Recorded" + (accuracyPoor ? " (Low GPS Accuracy)" : ""),
                    "Your GPS check-in at " + location.getName() + " was recorded at " + formattedTime + " (" + eval.status() + ").",
                    "ATTENDANCE"
            );
            notificationService.notifyAdmin(
                    tid,
                    "Employee GPS Check-In: " + displayName,
                    subjectId + " (" + displayName + ") checked in via GPS at " + location.getName()
                            + " at " + formattedTime + " (" + String.format("%.1fm", distance) + ").",
                    "CHECK_IN",
                    subjectId
            );
            sendAttendanceEmailIfEnabled(tid, employeeAccountId, displayName, "Check-In Recorded (GPS)",
                    "Your GPS check-in was recorded at " + formattedTime + " at " + location.getName() + " (" + eval.status().toUpperCase() + ").");
        }

        return Map.of(
                "message", "GPS attendance marked successfully! Your check-in has been recorded.",
                "method", "GPS",
                "distanceMeters", distance,
                "allowedRadiusMeters", radius,
                "record", toDto(saved, displayName, null)
        );
    }

    @Transactional(noRollbackFor = ApiException.class)
    public Map<String, Object> qrCheckIn(
            String tenantId,
            String subjectId,
            String externalEmployeeId,
            Long employeeAccountId,
            String displayName,
            QrCheckInRequest req,
            String ipAddress) {

        String tid = OtmsExistingDbService.normalizeTenant(tenantId);
        ZoneId zone = shiftService.resolveZoneId(tid);
        LocalDate today = LocalDate.now(zone);

        Optional<PortalAttendanceRecord> existingOpt = attendanceRepository
                .findByTenantIdAndSubjectTypeAndSubjectIdIgnoreCaseAndAttendanceDate(tid, "EMPLOYEE", subjectId, today);
        if (existingOpt.isPresent() && existingOpt.get().getCheckInTime() != null) {
            throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_CHECK_IN",
                    "You have already checked in today.");
        }

        var verified = qrAttendanceService.verifyAndConsumeForEmployee(req.qrToken(), tid, subjectId, ipAddress);

        WorkplaceLocation location = null;
        if (verified.locationId() != null) {
            location = locationRepository.findByIdAndTenantId(verified.locationId(), tid).orElse(null);
        }
        if (location == null) {
            location = assignmentRepository
                    .findByTenantIdAndSubjectTypeAndSubjectIdIgnoreCase(tid, "EMPLOYEE", subjectId)
                    .filter(EmployeeWorkplaceAssignment::isActive)
                    .map(EmployeeWorkplaceAssignment::getLocation)
                    .orElse(null);
        }

        Instant now = Instant.now();
        ShiftEvaluation eval = evaluateCheckIn(tid, "EMPLOYEE", subjectId, now, zone);

        PortalAttendanceRecord record = existingOpt.orElseGet(PortalAttendanceRecord::new);
        record.setTenantId(tid);
        record.setSubjectType("EMPLOYEE");
        record.setSubjectId(subjectId);
        record.setExternalEmployeeId(externalEmployeeId);
        record.setAttendanceDate(today);
        record.setCheckInTime(now);
        record.setStatus(eval.status());
        record.setGpsVerified(false);
        record.setVerificationStatus("QR_VERIFIED");
        record.setLocation(location);
        record.setSource("QR");
        record.setQrTokenId(verified.tokenId());
        record.setShiftId(eval.shiftId());
        record.setShiftName(eval.shiftName());
        record.setLateMinutes(eval.lateMinutes());
        record.setUpdatedAt(now);

        PortalAttendanceRecord saved = attendanceRepository.save(record);

        auditService.log(tid, saved.getId(), "EMPLOYEE", subjectId, today, "QR_CHECK_IN",
                null, eval.status(), null, now, null, null,
                "Verified dynamic company QR token " + verified.tokenId(),
                subjectId, "EMPLOYEE", null, null, null, null, ipAddress);

        String formattedTime = LocalTime.ofInstant(now, zone).format(DateTimeFormatter.ofPattern("HH:mm:ss"));
        if (employeeAccountId != null) {
            notificationService.notifyEmployee(
                    employeeAccountId,
                    "QR Check-In Recorded",
                    "Your dynamic company QR check-in was recorded at " + formattedTime + " (" + eval.status() + ").",
                    "ATTENDANCE"
            );
            notificationService.notifyAdmin(
                    tid,
                    "Employee QR Check-In: " + displayName,
                    subjectId + " (" + displayName + ") checked in via Company QR at " + formattedTime + " (" + eval.status() + ").",
                    "QR_CHECK_IN",
                    subjectId
            );
            sendAttendanceEmailIfEnabled(tid, employeeAccountId, displayName, "Check-In Recorded (QR)",
                    "Your Company QR check-in was recorded at " + formattedTime + " (" + eval.status().toUpperCase() + ").");
        }

        return Map.of(
                "message", "QR Check-In recorded successfully!",
                "method", "QR",
                "record", toDto(saved, displayName, null)
        );
    }

    /**
     * Common Check-Out for both GPS and QR Check-In employees.
     * No GPS verification required. No QR scanning required.
     */
    @Transactional(noRollbackFor = ApiException.class)
    public Map<String, Object> commonCheckOut(
            String tenantId,
            String subjectType,
            String subjectId,
            Long employeeAccountId,
            String displayName,
            String ipAddress) {

        String tid = OtmsExistingDbService.normalizeTenant(tenantId);
        ZoneId zone = shiftService.resolveZoneId(tid);
        LocalDate today = LocalDate.now(zone);

        PortalAttendanceRecord record = findActiveCheckInForCheckout(tid, subjectType, subjectId, today)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "NO_CHECK_IN",
                        "You must mark Check-In before marking Check-Out."));

        if (record.getCheckInTime() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "NO_CHECK_IN",
                    "You must mark Check-In before marking Check-Out.");
        }
        if (record.getCheckOutTime() != null) {
            throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_CHECK_OUT",
                    "You have already checked out today.");
        }

        Instant now = Instant.now();
        long minutes = Math.max(0, Duration.between(record.getCheckInTime(), now).toMinutes());
        int overtimeMinutes = calculateOvertimeMinutes(tid, subjectType, subjectId, record, minutes);

        record.setCheckOutTime(now);
        record.setTotalWorkingMinutes((int) minutes);
        record.setOvertimeMinutes(overtimeMinutes);
        record.setUpdatedAt(now);

        PortalAttendanceRecord saved = attendanceRepository.save(record);

        auditService.log(tid, saved.getId(), subjectType, subjectId, saved.getAttendanceDate(), "COMMON_CHECK_OUT",
                saved.getStatus(), saved.getStatus(), saved.getCheckInTime(), saved.getCheckInTime(),
                null, now, "Check-out recorded (" + minutes + " mins worked, source=" + saved.getSource() + ")",
                subjectId, subjectType, null, null, null, null, ipAddress);

        String formattedTime = LocalTime.ofInstant(now, zone).format(DateTimeFormatter.ofPattern("HH:mm:ss"));
        if (employeeAccountId != null) {
            notificationService.notifyEmployee(
                    employeeAccountId,
                    "Check-Out Recorded",
                    String.format("Your check-out was recorded at %s. Total worked: %dh %dm.",
                            formattedTime, minutes / 60, minutes % 60),
                    "ATTENDANCE"
            );
            notificationService.notifyAdmin(
                    tid,
                    "Employee Check-Out: " + displayName,
                    String.format("%s (%s) checked out at %s (%dh %dm worked, check-in via %s).",
                            subjectId, displayName, formattedTime, minutes / 60, minutes % 60, saved.getSource()),
                    "CHECK_OUT",
                    subjectId
            );
            sendAttendanceEmailIfEnabled(tid, employeeAccountId, displayName, "Check-Out Recorded",
                    String.format("Your check-out was recorded at %s. Total worked: %dh %dm.",
                            formattedTime, minutes / 60, minutes % 60));
        }

        return Map.of(
                "message", "Check-out recorded successfully!",
                "record", toDto(saved, displayName, null)
        );
    }

    @Transactional(noRollbackFor = ApiException.class)
    public Map<String, Object> gpsCheckOut(
            String tenantId,
            String subjectType,
            String subjectId,
            Long employeeAccountId,
            String displayName,
            GpsAttendanceRequest req,
            String ipAddress) {

        String tid = OtmsExistingDbService.normalizeTenant(tenantId);
        ZoneId zone = shiftService.resolveZoneId(tid);
        LocalDate today = LocalDate.now(zone);
        PortalAttendanceRecord record = findActiveCheckInForCheckout(tid, subjectType, subjectId, today)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "NO_CHECK_IN",
                        "You must mark Check-In before marking Check-Out."));

        if (record.getCheckInTime() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "NO_CHECK_IN",
                    "You must mark Check-In before marking Check-Out.");
        }
        if (record.getCheckOutTime() != null) {
            throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_CHECK_OUT",
                    "You have already checked out today.");
        }

        WorkplaceLocation location = requireAssignedLocation(tid, subjectType, subjectId);
        geoService.validateCoordinates(req.latitude(), req.longitude());

        double maxAccuracy = location.getMaxAccuracyMeters() > 0
                ? location.getMaxAccuracyMeters()
                : properties.attendance().maxGpsAccuracyMeters();

        double distanceOut = geoService.calculateHaversineDistanceMeters(
                req.latitude(), req.longitude(), location.getLatitude(), location.getLongitude());
        double radius = location.getRadiusMeters() > 0
                ? location.getRadiusMeters()
                : properties.attendance().defaultRadiusMeters();

        boolean accuracyPoorOut = req.accuracyMeters() > maxAccuracy;
        boolean circleOverlapsOut = (distanceOut + radius) <= req.accuracyMeters();

        if (accuracyPoorOut && !circleOverlapsOut) {
            recordFailedAttempt(tid, subjectType, subjectId, today, "CHECK_OUT_LOW_ACCURACY",
                    String.format("GPS accuracy %.0fm exceeds limit %.0fm and employee is %.1fm from office",
                            req.accuracyMeters(), maxAccuracy, distanceOut),
                    req, distanceOut, displayName, ipAddress);
            throw new ApiException(HttpStatus.BAD_REQUEST, "GPS_ACCURACY_TOO_LOW",
                    String.format("GPS accuracy is %.0fm (limit: %.0fm). Please enable High-Accuracy GPS and retry.",
                            req.accuracyMeters(), maxAccuracy));
        }

        if (distanceOut > radius) {
            recordFailedAttempt(tid, subjectType, subjectId, today, "CHECK_OUT_OUTSIDE_GEOFENCE",
                    String.format("Check-out distance %.1fm exceeded %.0fm radius at %s", distanceOut, radius, location.getName()),
                    req, distanceOut, displayName, ipAddress);
            throw new ApiException(HttpStatus.FORBIDDEN, "OUTSIDE_GEOFENCE",
                    String.format("You are %.1fm away from your office (%s). The allowed check-out zone is %.0fm.",
                            distanceOut, location.getName(), radius));
        }

        Instant now = Instant.now();
        long minutes = Math.max(0, Duration.between(record.getCheckInTime(), now).toMinutes());
        int overtimeMinutes = calculateOvertimeMinutes(tid, subjectType, subjectId, record, minutes);

        record.setCheckOutTime(now);
        record.setTotalWorkingMinutes((int) minutes);
        record.setOvertimeMinutes(overtimeMinutes);
        record.setCheckOutLat(req.latitude());
        record.setCheckOutLng(req.longitude());
        record.setCheckOutAccuracyM(req.accuracyMeters());
        record.setCheckOutDistanceM(distanceOut);
        record.setUpdatedAt(now);

        PortalAttendanceRecord saved = attendanceRepository.save(record);

        auditService.log(tid, saved.getId(), subjectType, subjectId, saved.getAttendanceDate(), "GPS_CHECK_OUT",
                saved.getStatus(), saved.getStatus(), saved.getCheckInTime(), saved.getCheckInTime(),
                null, now, "Checked out within " + distanceOut + "m (" + minutes + " mins worked)",
                subjectId, subjectType, req.latitude(), req.longitude(), req.accuracyMeters(), distanceOut, ipAddress);

        String formattedTime = LocalTime.ofInstant(now, zone).format(DateTimeFormatter.ofPattern("HH:mm:ss"));
        if (employeeAccountId != null) {
            notificationService.notifyEmployee(
                    employeeAccountId,
                    "Check-Out Recorded",
                    String.format("Your check-out at %s was recorded at %s. Total worked: %dh %dm.",
                            location.getName(), formattedTime, minutes / 60, minutes % 60),
                    "ATTENDANCE"
            );
            notificationService.notifyAdmin(
                    tid,
                    "Employee Check-Out: " + displayName,
                    String.format("%s (%s) checked out at %s at %s (%dh %dm worked).",
                            subjectId, displayName, location.getName(), formattedTime, minutes / 60, minutes % 60),
                    "CHECK_OUT",
                    subjectId
            );
        }

        return Map.of(
                "message", "Check-out recorded successfully!",
                "distanceMeters", distanceOut,
                "allowedRadiusMeters", radius,
                "record", toDto(saved, displayName, null)
        );
    }

    public Optional<AttendanceRecordDto> getTodayForSubject(String tenantId, String subjectType, String subjectId, String name, String dept) {
        String tid = OtmsExistingDbService.normalizeTenant(tenantId);
        ZoneId zone = shiftService.resolveZoneId(tid);
        LocalDate today = LocalDate.now(zone);
        return findActiveCheckInForCheckout(tid, subjectType, subjectId, today)
                .map(r -> toDto(r, name, dept));
    }

    public List<AttendanceRecordDto> getHistoryForSubject(
            String tenantId, String subjectType, String subjectId, String name, String dept, LocalDate startDate, LocalDate endDate) {
        String tid = OtmsExistingDbService.normalizeTenant(tenantId);
        List<PortalAttendanceRecord> records = (startDate != null && endDate != null)
                ? attendanceRepository.findByTenantIdAndSubjectTypeAndSubjectIdIgnoreCaseAndAttendanceDateBetweenOrderByAttendanceDateDesc(
                        tid, subjectType, subjectId, startDate, endDate)
                : attendanceRepository.findByTenantIdAndSubjectTypeAndSubjectIdIgnoreCaseOrderByAttendanceDateDesc(tid, subjectType, subjectId);
        return records.stream().map(r -> toDto(r, name, dept)).toList();
    }

    public AttendanceRecordDto toDto(PortalAttendanceRecord r, String employeeName, String department) {
        return new AttendanceRecordDto(
                r.getId(),
                r.getSubjectType(),
                r.getSubjectId(),
                employeeName,
                department,
                r.getAttendanceDate(),
                r.getCheckInTime(),
                r.getCheckOutTime(),
                r.getTotalWorkingMinutes(),
                r.getStatus(),
                r.isGpsVerified(),
                r.getVerificationStatus(),
                r.getCheckInDistanceM(),
                r.getCheckOutDistanceM(),
                r.getCheckInAccuracyM(),
                r.getLocation() != null ? r.getLocation().getName() : null,
                r.getSource(),
                r.getManualReason(),
                r.getModifiedByAdminId(),
                r.getModifiedAt(),
                r.getQrTokenId(),
                r.getShiftId(),
                r.getShiftName(),
                r.getLateMinutes(),
                r.getOvertimeMinutes()
        );
    }

    public Map<String, ExistingEmployee> existingEmployeesByExternalId(String tenantId) {
        return existingDbService.findAllEmployeesByTenant(tenantId).stream()
                .collect(Collectors.toMap(ExistingEmployee::id, Function.identity(), (a, b) -> a));
    }

    private Optional<PortalAttendanceRecord> findActiveCheckInForCheckout(String tid, String subjectType, String subjectId, LocalDate today) {
        Optional<PortalAttendanceRecord> todayOpt = attendanceRepository
                .findByTenantIdAndSubjectTypeAndSubjectIdIgnoreCaseAndAttendanceDate(tid, subjectType, subjectId, today);
        if (todayOpt.isPresent()) return todayOpt;

        // Handle overnight shift check-out on the morning after check-in
        Optional<PortalAttendanceRecord> yesterdayOpt = attendanceRepository
                .findByTenantIdAndSubjectTypeAndSubjectIdIgnoreCaseAndAttendanceDate(tid, subjectType, subjectId, today.minusDays(1));
        if (yesterdayOpt.isPresent() && yesterdayOpt.get().getCheckInTime() != null && yesterdayOpt.get().getCheckOutTime() == null) {
            return yesterdayOpt;
        }
        return Optional.empty();
    }

    private WorkplaceLocation requireAssignedLocation(String tenantId, String subjectType, String subjectId) {
        EmployeeWorkplaceAssignment assignment = assignmentRepository
                .findByTenantIdAndSubjectTypeAndSubjectIdIgnoreCase(tenantId, subjectType, subjectId)
                .filter(EmployeeWorkplaceAssignment::isActive)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "NO_WORKPLACE_ASSIGNED",
                        "No workplace location is assigned to your profile. Contact Admin."));

        WorkplaceLocation location = assignment.getLocation();
        if (location == null || !location.isActive()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "WORKPLACE_INACTIVE",
                    "Your assigned workplace location is currently inactive. Contact Admin.");
        }
        return location;
    }

    private record ShiftEvaluation(String status, int lateMinutes, Long shiftId, String shiftName) {}

    private ShiftEvaluation evaluateCheckIn(String tenantId, String subjectType, String subjectId, Instant checkInInstant, ZoneId zone) {
        LocalTime nowLocal = LocalTime.ofInstant(checkInInstant, zone);
        CompanyShiftConfig cfg = shiftService.getOrCreateConfig(tenantId);

        if ("EMPLOYEE".equalsIgnoreCase(subjectType)) {
            Optional<WorkShift> shiftOpt = shiftService.resolveAssignedShift(tenantId, subjectId);
            if (shiftOpt.isPresent()) {
                WorkShift shift = shiftOpt.get();
                int grace = shift.getGraceMinutes() > 0 ? shift.getGraceMinutes() : cfg.getLateGraceMinutes();
                LocalTime deadline = shift.getStartTime().plusMinutes(grace);

                // ── Overtime check-in: employee logs in after shift end ──────────
                // If the check-in is after the shift END time (not start), this is
                // overtime work — treat as "present" with zero late minutes.
                // Example: shift 09:00–18:00, employee checks in at 19:00 → overtime present
                if (!shift.isOvernight()) {
                    boolean afterShiftEnd = nowLocal.isAfter(shift.getEndTime());
                    if (afterShiftEnd) {
                        // Overtime check-in: present, 0 late minutes
                        return new ShiftEvaluation("present", 0, shift.getId(), shift.getName());
                    }
                    boolean isLate = nowLocal.isAfter(deadline);
                    int lateMins = isLate ? (int) Duration.between(shift.getStartTime(), nowLocal).toMinutes() : 0;
                    return new ShiftEvaluation(isLate ? "late" : "present", Math.max(0, lateMins), shift.getId(), shift.getName());
                } else {
                    // Overnight shift e.g. 22:00 to 07:00
                    if (!nowLocal.isBefore(shift.getStartTime().minusHours(2))) {
                        boolean isLate = nowLocal.isAfter(deadline);
                        int lateMins = isLate ? (int) Duration.between(shift.getStartTime(), nowLocal).toMinutes() : 0;
                        return new ShiftEvaluation(isLate ? "late" : "present", Math.max(0, lateMins), shift.getId(), shift.getName());
                    } else {
                        // Checked in after midnight in overnight shift — could be overtime
                        boolean afterOvernightEnd = nowLocal.isAfter(shift.getEndTime());
                        if (afterOvernightEnd) {
                            return new ShiftEvaluation("present", 0, shift.getId(), shift.getName());
                        }
                        int lateMins = (int) (Duration.between(shift.getStartTime(), LocalTime.MAX).toMinutes() + 1 + nowLocal.toSecondOfDay() / 60);
                        return new ShiftEvaluation("late", Math.max(0, lateMins), shift.getId(), shift.getName());
                    }
                }
            }
        }

        ExistingSettings settings = existingDbService.getCompanySettings(tenantId);
        String startStr = settings.workStartTime() != null && settings.workStartTime().length() >= 5
                ? settings.workStartTime() : "09:30:00";
        LocalTime workStart = LocalTime.parse(startStr.length() == 5 ? startStr + ":00" : startStr);
        boolean late = nowLocal.isAfter(workStart);
        int lateMins = late ? (int) Math.max(0, Duration.between(workStart, nowLocal).toMinutes()) : 0;
        return new ShiftEvaluation(late ? "late" : "present", lateMins, null, null);
    }

    private int calculateOvertimeMinutes(String tenantId, String subjectType, String subjectId, PortalAttendanceRecord record, long workedMinutes) {
        CompanyShiftConfig cfg = shiftService.getOrCreateConfig(tenantId);
        long expectedMinutes = 480; // 8h default
        if ("EMPLOYEE".equalsIgnoreCase(subjectType)) {
            Optional<WorkShift> shiftOpt = shiftService.resolveAssignedShift(tenantId, subjectId);
            if (shiftOpt.isPresent()) {
                WorkShift s = shiftOpt.get();
                long diff = Duration.between(s.getStartTime(), s.getEndTime()).toMinutes();
                if (s.isOvernight() || diff <= 0) diff += 24 * 60;
                expectedMinutes = diff;
            }
        }
        long ot = workedMinutes - expectedMinutes;
        return ot > cfg.getOvertimeGraceMinutes() ? (int) ot : 0;
    }

    private void sendAttendanceEmailIfEnabled(String tenantId, Long accountId, String displayName, String subject, String body) {
        try {
            CompanyNotificationSettings cfg = tenantSettingsService.getOrCreateNotificationSettings(tenantId);
            if (!cfg.isEmailEnabled() || !cfg.isAttendanceEmailsEnabled()) return;
            EmployeePreference pref = preferenceRepository.findByAccountId(accountId).orElse(null);
            if (pref != null && !pref.isEmailNotifications()) return;

            String email = resolveEmployeeEmail(accountId);
            if (email != null) {
                ExistingSettings company = existingDbService.getCompanySettings(tenantId);
                emailDispatchService.sendEmail(
                        tenantId,
                        email,
                        "[" + company.companyName() + "] " + subject,
                        "<p>Hello <strong>" + displayName + "</strong>,</p><p>" + body + "</p>",
                        true
                );
            }
        } catch (Exception ignored) {
            // Never fail attendance check-in/out if email delivery fails
        }
    }

    private String resolveEmployeeEmail(Long accountId) {
        EmployeeAccount acc = accountRepository.findById(accountId).orElse(null);
        if (acc == null) return null;
        ExistingEmployee existing = existingDbService.findByExternalId(acc.getExternalEmployeeId()).orElse(null);
        if (existing != null && existing.email() != null && !existing.email().isBlank()) return existing.email().trim();
        return profileRepository.findByAccountId(accountId)
                .map(EmployeeProfile::getPersonalEmail)
                .filter(e -> e != null && !e.isBlank())
                .orElse(null);
    }

    private void recordFailedAttempt(
            String tenantId, String subjectType, String subjectId, LocalDate date, String actionType,
            String reason, GpsAttendanceRequest req, Double distance, String displayName, String ipAddress) {
        auditService.log(tenantId, null, subjectType, subjectId, date, actionType,
                null, "REJECTED", null, null, null, null, reason,
                subjectId, subjectType, req.latitude(), req.longitude(), req.accuracyMeters(), distance, ipAddress);
        if ("EMPLOYEE".equalsIgnoreCase(subjectType)) {
            notificationService.notifyAdmin(
                    tenantId,
                    "Attendance Verification Failed: " + displayName,
                    subjectId + " (" + displayName + ") failed GPS verification: " + reason,
                    "VERIFICATION_FAILED",
                    subjectId
            );
        }
    }
}
