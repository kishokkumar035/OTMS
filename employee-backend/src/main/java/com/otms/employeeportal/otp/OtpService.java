package com.otms.employeeportal.otp;

import com.otms.employeeportal.authentication.EmployeeAuthService;
import com.otms.employeeportal.database.OtmsExistingDbService;
import com.otms.employeeportal.exception.ApiException;
import com.otms.employeeportal.settings.CompanySecuritySettings;
import com.otms.employeeportal.settings.EmailDispatchService;
import com.otms.employeeportal.settings.TenantSettingsService;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;

@Service
public class OtpService {

    public static final String PURPOSE_FORGOT_PASSWORD = "FORGOT_PASSWORD";
    public static final String PURPOSE_CHANGE_PASSWORD = "CHANGE_PASSWORD";

    private final OtpVerificationRepository otpRepository;
    private final TenantSettingsService settingsService;
    private final EmailDispatchService emailDispatchService;
    private final PasswordEncoder passwordEncoder;
    private final SecureRandom secureRandom = new SecureRandom();

    public OtpService(
            OtpVerificationRepository otpRepository,
            TenantSettingsService settingsService,
            EmailDispatchService emailDispatchService,
            PasswordEncoder passwordEncoder) {
        this.otpRepository = otpRepository;
        this.settingsService = settingsService;
        this.emailDispatchService = emailDispatchService;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public Map<String, Object> issueOtp(
            String tenantId,
            String subjectType,
            String subjectId,
            String email,
            String displayName,
            String purpose) {

        String tid = OtmsExistingDbService.normalizeTenant(tenantId);
        if (email == null || email.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "EMAIL_NOT_CONFIGURED",
                    "No registered email address found for this account. Contact your administrator.");
        }

        CompanySecuritySettings sec = settingsService.getOrCreateSecuritySettings(tid);
        Instant now = Instant.now();

        long hourlyCount = otpRepository.countByTenantIdAndSubjectTypeAndSubjectIdIgnoreCaseAndCreatedAtAfter(
                tid, subjectType, subjectId, now.minus(Duration.ofHours(1)));
        if (hourlyCount >= sec.getOtpRateLimitPerHour()) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "OTP_RATE_LIMITED",
                    "Too many OTP requests. Please try again later.");
        }

        otpRepository.findTopByTenantIdAndSubjectTypeAndSubjectIdIgnoreCaseAndPurposeAndUsedFalseOrderByCreatedAtDesc(
                tid, subjectType, subjectId, purpose).ifPresent(latest -> {
            if (latest.getResendAvailableAt().isAfter(now)) {
                long waitSec = Math.max(1, Duration.between(now, latest.getResendAvailableAt()).getSeconds());
                throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "OTP_COOLDOWN",
                        "Please wait " + waitSec + " seconds before requesting another OTP.");
            }
        });

        // Invalidate previous active OTPs for this subject + purpose
        List<OtpVerification> previous = otpRepository
                .findByTenantIdAndSubjectTypeAndSubjectIdIgnoreCaseAndPurposeAndUsedFalse(tid, subjectType, subjectId, purpose);
        if (!previous.isEmpty()) {
            previous.forEach(o -> o.setUsed(true));
            otpRepository.saveAll(previous);
        }

        String rawOtp = String.format("%06d", secureRandom.nextInt(1_000_000));
        int expirySec = Math.max(60, sec.getOtpExpirySeconds());
        int cooldownSec = Math.max(15, sec.getOtpResendCooldownSeconds());

        OtpVerification entity = new OtpVerification();
        entity.setTenantId(tid);
        entity.setSubjectType(subjectType);
        entity.setSubjectId(subjectId);
        entity.setEmail(email.trim());
        entity.setPurpose(purpose);
        entity.setOtpHash(passwordEncoder.encode(rawOtp));
        entity.setMaxAttempts(Math.max(3, sec.getOtpMaxAttempts()));
        entity.setExpiresAt(now.plusSeconds(expirySec));
        entity.setResendAvailableAt(now.plusSeconds(cooldownSec));
        otpRepository.save(entity);

        String actionLabel = PURPOSE_FORGOT_PASSWORD.equals(purpose) ? "Password Reset" : "Password Change";
        String body = "<p>Hello <strong>" + (displayName != null ? displayName : subjectId) + "</strong>,</p>"
                + "<p>Your 6-digit OTMS verification OTP for <strong>" + actionLabel + "</strong> is:</p>"
                + "<h2 style='letter-spacing:4px;font-family:monospace;'>" + rawOtp + "</h2>"
                + "<p>This code expires in <strong>" + (expirySec / 60) + " minute(s)</strong> and can only be used once.</p>"
                + "<p>If you did not request this, please ignore this email or contact your administrator.</p>";

        var delivery = emailDispatchService.sendEmail(tid, email.trim(), "OTMS " + actionLabel + " OTP Verification", body, true);

        return Map.of(
                "otpSent", true,
                "emailDispatched", delivery.sent(),
                "deliveryStatus", delivery.status(),
                "maskedEmail", EmailDispatchService.maskEmail(email.trim()),
                "expiresInSeconds", expirySec,
                "resendCooldownSeconds", cooldownSec,
                "message", "A 6-digit verification OTP has been sent to " + EmailDispatchService.maskEmail(email.trim()) + "."
        );
    }

    @Transactional(noRollbackFor = ApiException.class)
    public String verifyOtp(String tenantId, String subjectType, String subjectId, String purpose, String rawOtp) {
        String tid = OtmsExistingDbService.normalizeTenant(tenantId);
        if (rawOtp == null || !rawOtp.trim().matches("\\d{6}")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_OTP", "Enter a valid 6-digit OTP.");
        }

        OtpVerification otp = otpRepository
                .findTopByTenantIdAndSubjectTypeAndSubjectIdIgnoreCaseAndPurposeAndUsedFalseOrderByCreatedAtDesc(
                        tid, subjectType, subjectId, purpose)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "OTP_NOT_FOUND",
                        "No active OTP found. Please request a new OTP."));

        Instant now = Instant.now();
        if (otp.getExpiresAt().isBefore(now)) {
            otp.setUsed(true);
            otpRepository.save(otp);
            throw new ApiException(HttpStatus.BAD_REQUEST, "OTP_EXPIRED", "This OTP has expired. Please request a new one.");
        }
        if (otp.getAttempts() >= otp.getMaxAttempts()) {
            otp.setUsed(true);
            otpRepository.save(otp);
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "OTP_MAX_ATTEMPTS",
                    "Maximum incorrect OTP attempts reached. Please request a new OTP.");
        }

        if (!passwordEncoder.matches(rawOtp.trim(), otp.getOtpHash())) {
            int nextAttempts = otp.getAttempts() + 1;
            otp.setAttempts(nextAttempts);
            if (nextAttempts >= otp.getMaxAttempts()) {
                otp.setUsed(true);
            }
            otpRepository.save(otp);
            int remaining = Math.max(0, otp.getMaxAttempts() - nextAttempts);
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_OTP",
                    remaining > 0 ? ("Incorrect OTP. " + remaining + " attempt(s) remaining.")
                            : "Maximum incorrect OTP attempts reached. Request a new OTP.");
        }

        byte[] tokenBytes = new byte[32];
        secureRandom.nextBytes(tokenBytes);
        String verifyToken = Base64.getUrlEncoder().withoutPadding().encodeToString(tokenBytes);

        otp.setVerified(true);
        otp.setVerifyTokenHash(EmployeeAuthService.sha256(verifyToken));
        otpRepository.save(otp);
        return verifyToken;
    }

    @Transactional(noRollbackFor = ApiException.class)
    public void consumeVerifiedOtpOrCode(
            String tenantId,
            String subjectType,
            String subjectId,
            String purpose,
            String verificationToken,
            String rawOtp) {

        String tid = OtmsExistingDbService.normalizeTenant(tenantId);
        Instant now = Instant.now();

        if (verificationToken != null && !verificationToken.isBlank()) {
            OtpVerification otp = otpRepository.findByVerifyTokenHashAndUsedFalse(EmployeeAuthService.sha256(verificationToken.trim()))
                    .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "OTP_VERIFICATION_INVALID",
                            "OTP verification token is invalid or already used."));
            if (!tid.equalsIgnoreCase(otp.getTenantId())
                    || !subjectType.equalsIgnoreCase(otp.getSubjectType())
                    || !subjectId.equalsIgnoreCase(otp.getSubjectId())
                    || !purpose.equalsIgnoreCase(otp.getPurpose())) {
                throw new ApiException(HttpStatus.FORBIDDEN, "OTP_ACCOUNT_MISMATCH", "OTP verification does not match this account.");
            }
            if (!otp.isVerified() || otp.getExpiresAt().isBefore(now)) {
                otp.setUsed(true);
                otpRepository.save(otp);
                throw new ApiException(HttpStatus.BAD_REQUEST, "OTP_EXPIRED", "OTP verification expired. Request a new OTP.");
            }
            otp.setUsed(true);
            otpRepository.save(otp);
            return;
        }

        if (rawOtp != null && !rawOtp.isBlank()) {
            String token = verifyOtp(tid, subjectType, subjectId, purpose, rawOtp);
            consumeVerifiedOtpOrCode(tid, subjectType, subjectId, purpose, token, null);
            return;
        }

        throw new ApiException(HttpStatus.BAD_REQUEST, "OTP_REQUIRED", "Email OTP verification is required.");
    }
}
