package com.otms.employeeportal.correction;

import com.otms.employeeportal.attendance.PortalAttendanceRecord;
import com.otms.employeeportal.attendance.PortalAttendanceRepository;
import com.otms.employeeportal.audit.AuditService;
import com.otms.employeeportal.authentication.EmployeeAccount;
import com.otms.employeeportal.authentication.EmployeeAccountRepository;
import com.otms.employeeportal.database.OtmsExistingDbService;
import com.otms.employeeportal.exception.ApiException;
import com.otms.employeeportal.notification.NotificationService;
import com.otms.employeeportal.shift.ShiftService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

@Service
public class CorrectionService {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");

    private final AttendanceCorrectionRepository correctionRepository;
    private final PortalAttendanceRepository attendanceRepository;
    private final EmployeeAccountRepository accountRepository;
    private final NotificationService notificationService;
    private final AuditService auditService;
    private final ShiftService shiftService;

    public CorrectionService(
            AttendanceCorrectionRepository correctionRepository,
            PortalAttendanceRepository attendanceRepository,
            EmployeeAccountRepository accountRepository,
            NotificationService notificationService,
            AuditService auditService,
            ShiftService shiftService) {
        this.correctionRepository = correctionRepository;
        this.attendanceRepository = attendanceRepository;
        this.accountRepository = accountRepository;
        this.notificationService = notificationService;
        this.auditService = auditService;
        this.shiftService = shiftService;
    }

    @Transactional
    public CorrectionRequestDto submitRequest(
            Long accountId,
            LocalDate date,
            String reason,
            String requestedCheckIn,
            String requestedCheckOut,
            MultipartFile document) {

        EmployeeAccount account = accountRepository.findById(accountId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Employee account not found."));

        String tenantId = account.getTenantId();
        ZoneId zone = shiftService.resolveZoneId(tenantId);
        LocalDate today = LocalDate.now(zone);

        if (date.isAfter(today)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "FUTURE_DATE",
                    "Cannot submit a correction request for a future date.");
        }

        if (reason == null || reason.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "REASON_REQUIRED", "Reason is required.");
        }

        boolean hasPending = correctionRepository.existsByTenantIdAndEmployeeCodeIgnoreCaseAndAttendanceDateAndStatusIn(
                tenantId, account.getEmployeeCode(), date, List.of("PENDING"));
        if (hasPending) {
            throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_REQUEST",
                    "A pending correction request already exists for " + date + ". Wait for the existing request to be reviewed.");
        }

        Optional<PortalAttendanceRecord> existing = attendanceRepository
                .findByTenantIdAndSubjectTypeAndSubjectIdIgnoreCaseAndAttendanceDate(
                        tenantId, "EMPLOYEE", account.getEmployeeCode(), date);

        AttendanceCorrectionRequest req = new AttendanceCorrectionRequest();
        req.setTenantId(tenantId);
        req.setAccount(account);
        req.setEmployeeCode(account.getEmployeeCode());
        req.setExternalEmployeeId(account.getExternalEmployeeId());
        req.setAttendanceDate(date);
        req.setReason(reason.trim());
        req.setRequestedCheckIn(requestedCheckIn != null && !requestedCheckIn.isBlank() ? requestedCheckIn.trim() : null);
        req.setRequestedCheckOut(requestedCheckOut != null && !requestedCheckOut.isBlank() ? requestedCheckOut.trim() : null);
        req.setStatus("PENDING");

        existing.ifPresent(r -> {
            req.setCurrentStatus(r.getStatus());
            req.setCurrentCheckIn(r.getCheckInTime());
            req.setCurrentCheckOut(r.getCheckOutTime());
        });

        if (document != null && !document.isEmpty()) {
            try {
                req.setDocumentName(document.getOriginalFilename());
                req.setDocumentContentType(document.getContentType());
                req.setDocumentData(document.getBytes());
            } catch (IOException e) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "DOCUMENT_READ_ERROR",
                        "Failed to read the uploaded document.");
            }
        }

        AttendanceCorrectionRequest saved = correctionRepository.save(req);

        notificationService.notifyAdmin(
                tenantId,
                "Correction Request: " + account.getEmployeeCode(),
                reason.trim(),
                "CORRECTION",
                account.getEmployeeCode()
        );

        auditService.log(
                tenantId, null, "EMPLOYEE", account.getEmployeeCode(), date,
                "CORRECTION_SUBMITTED", null, "PENDING",
                null, null, null, null,
                "Employee submitted correction request for " + date,
                account.getEmployeeCode(), "EMPLOYEE",
                null, null, null, null, null
        );

        return toDto(saved);
    }

    public List<CorrectionRequestDto> getMyRequests(Long accountId) {
        return correctionRepository.findByAccountIdOrderByCreatedAtDesc(accountId)
                .stream().map(this::toDto).toList();
    }

    public Optional<CorrectionRequestDto> getMyRequestForDate(Long accountId, LocalDate date) {
        return correctionRepository.findByAccountIdOrderByCreatedAtDesc(accountId)
                .stream()
                .filter(r -> r.getAttendanceDate().equals(date))
                .findFirst()
                .map(this::toDto);
    }

    public AttendanceCorrectionRequest getMyRequestById(Long accountId, Long requestId) {
        return correctionRepository.findByIdAndAccountId(requestId, accountId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Correction request not found."));
    }

    public List<CorrectionRequestDto> adminListRequests(
            String tenantId,
            String status,
            String employeeCode,
            LocalDate startDate,
            LocalDate endDate) {

        Stream<AttendanceCorrectionRequest> stream;

        if (startDate != null && endDate != null) {
            stream = correctionRepository
                    .findByTenantIdAndAttendanceDateBetweenOrderByCreatedAtDesc(tenantId, startDate, endDate)
                    .stream();
        } else if (status != null && !status.isBlank()) {
            stream = correctionRepository
                    .findByTenantIdAndStatusOrderByCreatedAtDesc(tenantId, status.toUpperCase())
                    .stream();
        } else {
            stream = correctionRepository
                    .findByTenantIdOrderByCreatedAtDesc(tenantId)
                    .stream();
        }

        if (status != null && !status.isBlank()) {
            stream = stream.filter(r -> r.getStatus().equalsIgnoreCase(status));
        }
        if (employeeCode != null && !employeeCode.isBlank()) {
            stream = stream.filter(r -> r.getEmployeeCode().equalsIgnoreCase(employeeCode.trim()));
        }

        return stream.map(this::toDto).toList();
    }

    public CorrectionRequestDto adminGetRequest(String tenantId, Long requestId) {
        return correctionRepository.findByIdAndTenantId(requestId, tenantId)
                .map(this::toDto)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Correction request not found."));
    }

    @Transactional
    public CorrectionRequestDto adminReviewRequest(
            String tenantId,
            Long requestId,
            String decision,
            String remarks,
            String approvedCheckInStr,
            String approvedCheckOutStr,
            String adminUsername) {

        AttendanceCorrectionRequest request = correctionRepository.findByIdAndTenantId(requestId, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Correction request not found."));

        if (!"PENDING".equals(request.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "REQUEST_ALREADY_REVIEWED",
                    "This request has already been " + request.getStatus().toLowerCase() + ".");
        }

        String upperDecision = decision != null ? decision.toUpperCase() : "";
        if (!"APPROVED".equals(upperDecision) && !"REJECTED".equals(upperDecision)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DECISION",
                    "Decision must be APPROVED or REJECTED.");
        }

        Instant now = Instant.now();
        LocalDate date = request.getAttendanceDate();
        Long accountId = request.getAccount().getId();

        if ("APPROVED".equals(upperDecision)) {
            ZoneId zone = shiftService.resolveZoneId(tenantId);

            Instant approvedCheckIn = parseTimeToInstant(approvedCheckInStr, date, zone, request.getCurrentCheckIn());
            Instant approvedCheckOut = parseTimeToInstant(approvedCheckOutStr, date, zone, request.getCurrentCheckOut());

            PortalAttendanceRecord record = attendanceRepository
                    .findByTenantIdAndSubjectTypeAndSubjectIdIgnoreCaseAndAttendanceDate(
                            tenantId, "EMPLOYEE", request.getEmployeeCode(), date)
                    .orElseGet(() -> {
                        PortalAttendanceRecord newRecord = new PortalAttendanceRecord();
                        newRecord.setTenantId(tenantId);
                        newRecord.setSubjectType("EMPLOYEE");
                        newRecord.setSubjectId(request.getEmployeeCode());
                        newRecord.setExternalEmployeeId(request.getExternalEmployeeId());
                        newRecord.setAttendanceDate(date);
                        newRecord.setCreatedAt(now);
                        return newRecord;
                    });

            String previousStatus = record.getStatus();
            Instant previousCheckIn = record.getCheckInTime();
            Instant previousCheckOut = record.getCheckOutTime();

            record.setStatus("present");
            record.setSource("CORRECTION");
            record.setVerificationStatus("ADMIN_APPROVED_CORRECTION");
            record.setGpsVerified(false);
            record.setModifiedByAdminId(adminUsername);
            record.setModifiedAt(now);
            record.setUpdatedAt(now);

            if (approvedCheckIn != null) {
                record.setCheckInTime(approvedCheckIn);
            }
            if (approvedCheckOut != null) {
                record.setCheckOutTime(approvedCheckOut);
            }

            if (record.getCheckInTime() != null && record.getCheckOutTime() != null) {
                long minutes = Math.max(0, Duration.between(record.getCheckInTime(), record.getCheckOutTime()).toMinutes());
                record.setTotalWorkingMinutes((int) minutes);
            }

            attendanceRepository.save(record);

            request.setApprovedCheckIn(approvedCheckIn);
            request.setApprovedCheckOut(approvedCheckOut);
            request.setApprovedStatus("present");

            auditService.log(
                    tenantId, record.getId(), "EMPLOYEE", request.getEmployeeCode(), date,
                    "CORRECTION_APPROVED", previousStatus, "present",
                    previousCheckIn, approvedCheckIn, previousCheckOut, approvedCheckOut,
                    remarks != null ? remarks : "Admin approved correction",
                    adminUsername, "ADMIN", null, null, null, null, null
            );

            notificationService.notifyEmployee(
                    accountId,
                    "Attendance Correction Approved",
                    "Your attendance correction for " + date + " has been approved.",
                    "CORRECTION"
            );

        } else {
            auditService.log(
                    tenantId, null, "EMPLOYEE", request.getEmployeeCode(), date,
                    "CORRECTION_REJECTED", "PENDING", "REJECTED",
                    null, null, null, null,
                    remarks != null ? remarks : "Admin rejected correction",
                    adminUsername, "ADMIN", null, null, null, null, null
            );

            notificationService.notifyEmployee(
                    accountId,
                    "Attendance Correction Rejected",
                    "Your correction request for " + date + " was rejected." +
                            (remarks != null && !remarks.isBlank() ? " Reason: " + remarks : ""),
                    "CORRECTION"
            );
        }

        request.setStatus(upperDecision);
        request.setAdminRemarks(remarks);
        request.setReviewedByAdminId(adminUsername);
        request.setReviewedAt(now);
        request.setUpdatedAt(now);

        AttendanceCorrectionRequest saved = correctionRepository.save(request);
        return toDto(saved);
    }

    private Instant parseTimeToInstant(String timeStr, LocalDate date, ZoneId zone, Instant fallback) {
        if (timeStr != null && !timeStr.isBlank()) {
            try {
                LocalTime time = LocalTime.parse(timeStr.trim(), TIME_FMT);
                return ZonedDateTime.of(date, time, zone).toInstant();
            } catch (Exception e) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_TIME",
                        "Invalid time format (expected HH:mm): " + timeStr);
            }
        }
        return fallback;
    }

    public CorrectionRequestDto toDto(AttendanceCorrectionRequest r) {
        return new CorrectionRequestDto(
                r.getId(),
                r.getTenantId(),
                r.getEmployeeCode(),
                r.getExternalEmployeeId(),
                r.getAttendanceDate(),
                r.getReason(),
                r.getRequestedCheckIn(),
                r.getRequestedCheckOut(),
                r.getDocumentData() != null && r.getDocumentData().length > 0,
                r.getDocumentName(),
                r.getCurrentStatus(),
                r.getCurrentCheckIn(),
                r.getCurrentCheckOut(),
                r.getStatus(),
                r.getAdminRemarks(),
                r.getReviewedByAdminId(),
                r.getReviewedAt(),
                r.getApprovedCheckIn(),
                r.getApprovedCheckOut(),
                r.getApprovedStatus(),
                r.getCreatedAt(),
                r.getUpdatedAt()
        );
    }
}
