package com.otms.employeeportal.leave;

import com.otms.employeeportal.authentication.EmployeeAccount;
import com.otms.employeeportal.authentication.EmployeeAccountRepository;
import com.otms.employeeportal.common.Dtos.LeaveApplicationDto;
import com.otms.employeeportal.common.Dtos.LeaveReviewRequest;
import com.otms.employeeportal.database.OtmsExistingDbService;
import com.otms.employeeportal.database.OtmsExistingDbService.ExistingEmployee;
import com.otms.employeeportal.employee.EmployeeProfile;
import com.otms.employeeportal.employee.EmployeeProfileRepository;
import com.otms.employeeportal.exception.ApiException;
import com.otms.employeeportal.notification.NotificationService;
import com.otms.employeeportal.settings.EmailDispatchService;
import com.otms.employeeportal.settings.TenantSettingsService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class LeaveService {

    private static final Set<String> VALID_LEAVE_TYPES = Set.of(
            "Casual Leave", "Sick Leave", "Emergency Leave", "Paid Leave", "Unpaid Leave"
    );

    private final LeaveApplicationRepository leaveRepository;
    private final EmployeeAccountRepository accountRepository;
    private final OtmsExistingDbService existingDbService;
    private final NotificationService notificationService;
    private final EmployeeProfileRepository profileRepository;
    private final TenantSettingsService tenantSettingsService;
    private final EmailDispatchService emailDispatchService;

    public LeaveService(
            LeaveApplicationRepository leaveRepository,
            EmployeeAccountRepository accountRepository,
            OtmsExistingDbService existingDbService,
            NotificationService notificationService,
            EmployeeProfileRepository profileRepository,
            TenantSettingsService tenantSettingsService,
            EmailDispatchService emailDispatchService) {
        this.leaveRepository = leaveRepository;
        this.accountRepository = accountRepository;
        this.existingDbService = existingDbService;
        this.notificationService = notificationService;
        this.profileRepository = profileRepository;
        this.tenantSettingsService = tenantSettingsService;
        this.emailDispatchService = emailDispatchService;
    }

    @Transactional
    public LeaveApplicationDto applyLeave(
            Long accountId,
            String leaveType,
            LocalDate startDate,
            LocalDate endDate,
            String reason,
            MultipartFile document) {

        EmployeeAccount account = accountRepository.findById(accountId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Account not found."));

        if (leaveType == null || !VALID_LEAVE_TYPES.contains(leaveType.trim())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_LEAVE_TYPE",
                    "Invalid leave type. Choose Casual Leave, Sick Leave, Emergency Leave, Paid Leave, or Unpaid Leave.");
        }
        if (startDate == null || endDate == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Start date and end date are required.");
        }
        if (endDate.isBefore(startDate)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DATE_RANGE", "End date cannot be earlier than start date.");
        }
        if (startDate.isBefore(LocalDate.now().minusDays(7))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DATE_RANGE", "Cannot apply leave more than 7 days in the past.");
        }
        if (reason == null || reason.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Leave reason is required.");
        }

        if (leaveRepository.existsOverlappingLeave(account.getId(), startDate, endDate)) {
            throw new ApiException(HttpStatus.CONFLICT, "OVERLAPPING_LEAVE",
                    "You already have an overlapping Pending or Approved leave request for these dates.");
        }

        String tid = OtmsExistingDbService.normalizeTenant(account.getTenantId());
        int days = (int) ChronoUnit.DAYS.between(startDate, endDate) + 1;
        LeaveApplication app = new LeaveApplication();
        app.setTenantId(tid);
        app.setAccount(account);
        app.setEmployeeCode(account.getEmployeeCode());
        app.setExternalEmployeeId(account.getExternalEmployeeId());
        app.setLeaveType(leaveType.trim());
        app.setStartDate(startDate);
        app.setEndDate(endDate);
        app.setTotalDays(days);
        app.setReason(reason.trim());
        app.setStatus("PENDING");

        if (document != null && !document.isEmpty()) {
            if (document.getSize() > 5 * 1024 * 1024) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Supporting document must be under 5MB.");
            }
            try {
                app.setDocumentName(document.getOriginalFilename());
                app.setDocumentContentType(document.getContentType());
                app.setDocumentData(document.getBytes());
            } catch (IOException e) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Failed to read uploaded document.");
            }
        }

        LeaveApplication saved = leaveRepository.save(app);

        ExistingEmployee existing = existingDbService.findByExternalId(account.getExternalEmployeeId()).orElse(null);
        String name = existing != null ? existing.name() : account.getEmployeeCode();

        notificationService.notifyAdmin(
                tid,
                "New Leave Application: " + name,
                String.format("%s (%s) requested %s from %s to %s (%d day(s)).",
                        account.getEmployeeCode(), name, saved.getLeaveType(), startDate, endDate, days),
                "LEAVE_APPLIED",
                account.getEmployeeCode()
        );

        return toDto(saved, existing);
    }

    public List<LeaveApplicationDto> getMyLeaves(Long accountId) {
        EmployeeAccount account = accountRepository.findById(accountId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Account not found."));
        ExistingEmployee existing = existingDbService.findByExternalId(account.getExternalEmployeeId()).orElse(null);
        return leaveRepository.findByAccountIdOrderByCreatedAtDesc(accountId).stream()
                .map(l -> toDto(l, existing))
                .toList();
    }

    public LeaveApplicationDto getMyLeaveById(Long accountId, Long leaveId) {
        LeaveApplication app = leaveRepository.findByIdAndAccountId(leaveId, accountId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Leave application not found."));
        ExistingEmployee existing = existingDbService.findByExternalId(app.getExternalEmployeeId()).orElse(null);
        return toDto(app, existing);
    }

    @Transactional
    public LeaveApplicationDto cancelMyLeave(Long accountId, Long leaveId) {
        LeaveApplication app = leaveRepository.findByIdAndAccountId(leaveId, accountId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Leave application not found."));

        if (!"PENDING".equalsIgnoreCase(app.getStatus())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "CANNOT_CANCEL",
                    "Only PENDING leave requests can be cancelled.");
        }

        app.setStatus("CANCELLED");
        app.setUpdatedAt(Instant.now());
        LeaveApplication saved = leaveRepository.save(app);

        ExistingEmployee existing = existingDbService.findByExternalId(app.getExternalEmployeeId()).orElse(null);
        String name = existing != null ? existing.name() : app.getEmployeeCode();
        notificationService.notifyAdmin(
                OtmsExistingDbService.normalizeTenant(app.getTenantId()),
                "Leave Cancelled: " + name,
                String.format("%s (%s) cancelled their %s request (%s to %s).",
                        app.getEmployeeCode(), name, app.getLeaveType(), app.getStartDate(), app.getEndDate()),
                "LEAVE_CANCELLED",
                app.getEmployeeCode()
        );

        return toDto(saved, existing);
    }

    public List<LeaveApplicationDto> getAllLeavesForAdmin(String tenantId, String statusFilter, String search) {
        String tid = OtmsExistingDbService.normalizeTenant(tenantId);
        List<LeaveApplication> list = (statusFilter != null && !statusFilter.isBlank())
                ? leaveRepository.findByTenantIdAndStatusOrderByCreatedAtDesc(tid, statusFilter.trim().toUpperCase())
                : leaveRepository.findByTenantIdOrderByCreatedAtDesc(tid);

        Map<String, ExistingEmployee> empMap = existingDbService.findAllEmployeesByTenant(tid).stream()
                .collect(Collectors.toMap(ExistingEmployee::id, Function.identity(), (a, b) -> a));

        String q = search != null ? search.trim().toLowerCase() : "";
        return list.stream()
                .map(l -> toDto(l, empMap.get(l.getExternalEmployeeId())))
                .filter(dto -> q.isEmpty()
                        || (dto.employeeName() != null && dto.employeeName().toLowerCase().contains(q))
                        || (dto.employeeCode() != null && dto.employeeCode().toLowerCase().contains(q))
                        || (dto.department() != null && dto.department().toLowerCase().contains(q)))
                .toList();
    }

    @Transactional
    public LeaveApplicationDto reviewLeave(String tenantId, Long leaveId, LeaveReviewRequest req, String adminUsername) {
        String tid = OtmsExistingDbService.normalizeTenant(tenantId);
        LeaveApplication app = leaveRepository.findByIdAndTenantId(leaveId, tid)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Leave application not found."));

        if (!"PENDING".equalsIgnoreCase(app.getStatus())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Leave request has already been processed (" + app.getStatus() + ").");
        }

        String decision = req.decision().trim().toUpperCase();
        if (!"APPROVED".equals(decision) && !"REJECTED".equals(decision)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Decision must be APPROVED or REJECTED.");
        }
        if ("REJECTED".equals(decision) && (req.remarks() == null || req.remarks().isBlank())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Please provide a rejection reason.");
        }

        app.setStatus(decision);
        app.setAdminRemarks(req.remarks() != null ? req.remarks().trim() : null);
        app.setReviewedByAdminId(adminUsername);
        app.setReviewedAt(Instant.now());
        app.setUpdatedAt(Instant.now());
        LeaveApplication saved = leaveRepository.save(app);

        String remarksSuffix = saved.getAdminRemarks() != null && !saved.getAdminRemarks().isBlank()
                ? " Remarks: " + saved.getAdminRemarks()
                : "";
        notificationService.notifyEmployee(
                saved.getAccount().getId(),
                "Leave Request " + ("APPROVED".equals(decision) ? "Approved" : "Rejected"),
                String.format("Your %s request (%s to %s) has been %s by Admin.%s",
                        saved.getLeaveType(), saved.getStartDate(), saved.getEndDate(), decision.toLowerCase(), remarksSuffix),
                "LEAVE"
        );

        ExistingEmployee existing = existingDbService.findByExternalId(saved.getExternalEmployeeId()).orElse(null);
        try {
            var nCfg = tenantSettingsService.getOrCreateNotificationSettings(tid);
            if (nCfg.isEmailEnabled() && nCfg.isLeaveEmailsEnabled()) {
                String email = existing != null && existing.email() != null && !existing.email().isBlank()
                        ? existing.email().trim()
                        : profileRepository.findByAccountId(saved.getAccount().getId())
                                .map(EmployeeProfile::getPersonalEmail).orElse(null);
                if (email != null && !email.isBlank()) {
                    String empName = existing != null ? existing.name() : saved.getEmployeeCode();
                    String company = existingDbService.getCompanySettings(tid).companyName();
                    emailDispatchService.sendEmail(
                            tid, email,
                            "[" + company + "] Leave Request " + ("APPROVED".equals(decision) ? "Approved" : "Rejected"),
                            "<p>Hello <strong>" + empName + "</strong>,</p>"
                                    + "<p>Your <strong>" + saved.getLeaveType() + "</strong> request ("
                                    + saved.getStartDate() + " to " + saved.getEndDate() + ") has been <strong>"
                                    + decision + "</strong> by " + adminUsername + ".</p>"
                                    + (remarksSuffix.isEmpty() ? "" : "<p>" + remarksSuffix + "</p>"),
                            true
                    );
                }
            }
        } catch (Exception ignored) {}
        return toDto(saved, existing);
    }

    public LeaveApplication getLeaveEntityForDocument(String tenantId, Long leaveId) {
        String tid = OtmsExistingDbService.normalizeTenant(tenantId);
        return leaveRepository.findByIdAndTenantId(leaveId, tid)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Leave application not found."));
    }

    private LeaveApplicationDto toDto(LeaveApplication l, ExistingEmployee existing) {
        return new LeaveApplicationDto(
                l.getId(),
                l.getEmployeeCode(),
                existing != null ? existing.name() : l.getEmployeeCode(),
                existing != null ? existing.department() : "",
                l.getLeaveType(),
                l.getStartDate(),
                l.getEndDate(),
                l.getTotalDays(),
                l.getReason(),
                l.getDocumentName(),
                l.getDocumentData() != null && l.getDocumentData().length > 0,
                l.getStatus(),
                l.getAdminRemarks(),
                l.getReviewedByAdminId(),
                l.getReviewedAt(),
                l.getCreatedAt()
        );
    }
}
