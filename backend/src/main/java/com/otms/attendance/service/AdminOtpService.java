package com.otms.attendance.service;

import com.otms.attendance.model.AdminOtpVerification;
import com.otms.attendance.model.CompanySettings;
import com.otms.attendance.model.User;
import com.otms.attendance.repository.AdminOtpVerificationRepository;
import com.otms.attendance.repository.CompanySettingsRepository;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.*;

@Service
public class AdminOtpService {

    private static final Logger log = LoggerFactory.getLogger(AdminOtpService.class);
    public static final String PURPOSE_FORGOT = "FORGOT_PASSWORD";
    public static final String PURPOSE_CHANGE = "CHANGE_PASSWORD";

    private final AdminOtpVerificationRepository otpRepository;
    private final CompanySettingsRepository settingsRepository;
    private final PasswordEncoder passwordEncoder;
    private final Environment env;
    private final SecretKeySpec aesKey;
    private final SecureRandom secureRandom = new SecureRandom();

    public AdminOtpService(
            AdminOtpVerificationRepository otpRepository,
            CompanySettingsRepository settingsRepository,
            PasswordEncoder passwordEncoder,
            Environment env,
            @Value("${app.jwt.secret}") String jwtSecret) {
        this.otpRepository = otpRepository;
        this.settingsRepository = settingsRepository;
        this.passwordEncoder = passwordEncoder;
        this.env = env;
        this.aesKey = deriveKey(jwtSecret);
    }

    public Map<String, Object> issueOtp(User user, String purpose) {
        if (user.getEmail() == null || user.getEmail().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No registered email address on this admin account.");
        }
        String tid = (user.getTenantId() != null && !user.getTenantId().isBlank()) ? user.getTenantId() : "TNT-DEFAULT";
        CompanySettings settings = loadSettings(tid);

        Instant now = Instant.now();
        long hourly = otpRepository.countByUserIdAndCreatedAtAfter(user.getId(), now.minus(Duration.ofHours(1)));
        if (hourly >= 10) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many OTP requests. Please try again later.");
        }

        otpRepository.findTopByUserIdAndPurposeAndUsedFalseOrderByCreatedAtDesc(user.getId(), purpose)
                .ifPresent(latest -> {
                    if (latest.getResendAvailableAt().isAfter(now)) {
                        long wait = Math.max(1, Duration.between(now, latest.getResendAvailableAt()).getSeconds());
                        throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Please wait " + wait + " seconds before requesting another OTP.");
                    }
                });

        var old = otpRepository.findByUserIdAndPurposeAndUsedFalse(user.getId(), purpose);
        if (!old.isEmpty()) {
            old.forEach(o -> o.setUsed(true));
            otpRepository.saveAll(old);
        }

        String rawOtp = String.format("%06d", secureRandom.nextInt(1_000_000));
        int expirySec = settings.getOtpExpirySeconds() > 0 ? settings.getOtpExpirySeconds() : 300;
        int cooldownSec = settings.getOtpResendCooldownSeconds() > 0 ? settings.getOtpResendCooldownSeconds() : 60;
        int maxAttempts = settings.getOtpMaxAttempts() > 0 ? settings.getOtpMaxAttempts() : 5;

        AdminOtpVerification rec = new AdminOtpVerification();
        rec.setTenantId(tid);
        rec.setUserId(user.getId());
        rec.setUsername(user.getUsername());
        rec.setEmail(user.getEmail().trim());
        rec.setPurpose(purpose);
        rec.setOtpHash(passwordEncoder.encode(rawOtp));
        rec.setMaxAttempts(maxAttempts);
        rec.setExpiresAt(now.plusSeconds(expirySec));
        rec.setResendAvailableAt(now.plusSeconds(cooldownSec));
        otpRepository.save(rec);

        String actionLabel = PURPOSE_FORGOT.equals(purpose) ? "Admin Password Reset" : "Admin Password Change";
        String body = "<p>Hello <strong>" + (user.getFullName() != null ? user.getFullName() : user.getUsername()) + "</strong>,</p>"
                + "<p>Your 6-digit OTMS verification OTP for <strong>" + actionLabel + "</strong> is:</p>"
                + "<h2 style='letter-spacing:4px;font-family:monospace;'>" + rawOtp + "</h2>"
                + "<p>This code expires in <strong>" + (expirySec / 60) + " minute(s)</strong> and can only be used once.</p>";

        boolean sent = dispatchEmail(settings, user.getEmail().trim(), "OTMS " + actionLabel + " OTP", body);
        return Map.of(
                "otpSent", true,
                "emailDispatched", sent,
                "maskedEmail", maskEmail(user.getEmail().trim()),
                "expiresInSeconds", expirySec,
                "resendCooldownSeconds", cooldownSec,
                "message", "A 6-digit verification OTP has been sent to " + maskEmail(user.getEmail().trim()) + "."
        );
    }

    public String verifyOtp(User user, String purpose, String rawOtp) {
        if (rawOtp == null || !rawOtp.trim().matches("\\d{6}")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a valid 6-digit OTP.");
        }
        AdminOtpVerification rec = otpRepository
                .findTopByUserIdAndPurposeAndUsedFalseOrderByCreatedAtDesc(user.getId(), purpose)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "No active OTP found. Please request a new OTP."));

        Instant now = Instant.now();
        if (rec.getExpiresAt().isBefore(now)) {
            rec.setUsed(true);
            otpRepository.save(rec);
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "OTP has expired. Request a new OTP.");
        }
        if (rec.getAttempts() >= rec.getMaxAttempts()) {
            rec.setUsed(true);
            otpRepository.save(rec);
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Maximum OTP attempts reached.");
        }
        if (!passwordEncoder.matches(rawOtp.trim(), rec.getOtpHash())) {
            rec.setAttempts(rec.getAttempts() + 1);
            if (rec.getAttempts() >= rec.getMaxAttempts()) rec.setUsed(true);
            otpRepository.save(rec);
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Incorrect OTP.");
        }

        byte[] b = new byte[32];
        secureRandom.nextBytes(b);
        String verifyToken = Base64.getUrlEncoder().withoutPadding().encodeToString(b);
        rec.setVerified(true);
        rec.setVerifyTokenHash(sha256(verifyToken));
        otpRepository.save(rec);
        return verifyToken;
    }

    public void consumeVerifiedOtpOrCode(User user, String purpose, String verificationToken, String rawOtp) {
        Instant now = Instant.now();
        if (verificationToken != null && !verificationToken.isBlank()) {
            AdminOtpVerification rec = otpRepository.findByVerifyTokenHashAndUsedFalse(sha256(verificationToken.trim()))
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "OTP verification token invalid or already used."));
            if (!user.getId().equals(rec.getUserId()) || !purpose.equals(rec.getPurpose())) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "OTP verification does not match account.");
            }
            if (!rec.isVerified() || rec.getExpiresAt().isBefore(now)) {
                rec.setUsed(true);
                otpRepository.save(rec);
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "OTP expired.");
            }
            rec.setUsed(true);
            otpRepository.save(rec);
            return;
        }
        if (rawOtp != null && !rawOtp.isBlank()) {
            String vt = verifyOtp(user, purpose, rawOtp);
            consumeVerifiedOtpOrCode(user, purpose, vt, null);
            return;
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Email OTP verification is required.");
    }

    public boolean isEmailOtpRequiredForChange(String tenantId) {
        return loadSettings(tenantId).isEmailOtpRequiredForChange();
    }

    public String encryptSecret(String plain) {
        try {
            byte[] iv = new byte[12];
            secureRandom.nextBytes(iv);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, aesKey, new GCMParameterSpec(128, iv));
            byte[] ct = c.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            byte[] out = new byte[iv.length + ct.length];
            System.arraycopy(iv, 0, out, 0, iv.length);
            System.arraycopy(ct, 0, out, iv.length, ct.length);
            return Base64.getEncoder().encodeToString(out);
        } catch (Exception e) {
            throw new IllegalStateException("Encryption failed", e);
        }
    }

    private boolean dispatchEmail(CompanySettings cfg, String to, String subject, String htmlBody) {
        String host = firstNonBlank(cfg.getSmtpHost(), env.getProperty("OTMS_SMTP_HOST"), env.getProperty("spring.mail.host"));
        String user = firstNonBlank(cfg.getSmtpUsername(), env.getProperty("OTMS_SMTP_USERNAME"), env.getProperty("spring.mail.username"));
        String pass = firstNonBlank(decryptSecret(cfg.getSmtpPasswordEnc()), env.getProperty("OTMS_SMTP_PASSWORD"), env.getProperty("spring.mail.password"));
        Integer port = cfg.getSmtpPort() != null ? cfg.getSmtpPort() : env.getProperty("OTMS_SMTP_PORT", Integer.class, 587);
        String from = firstNonBlank(cfg.getFromEmail(), user, env.getProperty("OTMS_SMTP_FROM"), "no-reply@otms.local");
        String fromName = firstNonBlank(cfg.getFromName(), cfg.getCompanyName(), "OTMS");

        if (host == null || host.isBlank()) {
            log.info("Admin OTP email skipped (SMTP host not configured) for {}", maskEmail(to));
            return false;
        }
        try {
            JavaMailSenderImpl sender = new JavaMailSenderImpl();
            sender.setHost(host);
            sender.setPort(port != null ? port : 587);
            if (user != null) sender.setUsername(user);
            if (pass != null) sender.setPassword(pass);
            sender.setDefaultEncoding(StandardCharsets.UTF_8.name());
            Properties p = sender.getJavaMailProperties();
            p.put("mail.transport.protocol", "smtp");
            p.put("mail.smtp.auth", String.valueOf(user != null && !user.isBlank()));
            p.put("mail.smtp.starttls.enable", String.valueOf(cfg.isSmtpUseTls()));
            p.put("mail.smtp.ssl.enable", String.valueOf(cfg.isSmtpUseSsl()));
            MimeMessage msg = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(msg, false, StandardCharsets.UTF_8.name());
            helper.setFrom(new InternetAddress(from, fromName));
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(htmlBody, true);
            sender.send(msg);
            return true;
        } catch (Exception ex) {
            log.warn("Admin OTP email failed for {}: {}", maskEmail(to), ex.getMessage());
            return false;
        }
    }

    private CompanySettings loadSettings(String tenantId) {
        String tid = (tenantId != null && !tenantId.isBlank()) ? tenantId : "TNT-DEFAULT";
        return settingsRepository.findByTenantId(tid)
                .or(() -> "TNT-DEFAULT".equals(tid) ? settingsRepository.findById("default") : Optional.empty())
                .orElseGet(CompanySettings::new);
    }

    private String decryptSecret(String enc) {
        if (enc == null || enc.isBlank()) return null;
        try {
            byte[] all = Base64.getDecoder().decode(enc);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, aesKey, new GCMParameterSpec(128, Arrays.copyOfRange(all, 0, 12)));
            return new String(c.doFinal(Arrays.copyOfRange(all, 12, all.length)), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return null;
        }
    }

    private static SecretKeySpec deriveKey(String secret) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(secret.getBytes(StandardCharsets.UTF_8));
            return new SecretKeySpec(Arrays.copyOf(d, 16), "AES");
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static String sha256(String v) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(v.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public static String maskEmail(String email) {
        if (email == null || !email.contains("@")) return "***";
        String[] parts = email.split("@", 2);
        String p = parts[0].length() <= 2 ? parts[0].substring(0, 1) : parts[0].substring(0, 2);
        return p + "***@" + parts[1];
    }

    private static String firstNonBlank(String... vals) {
        for (String v : vals) if (v != null && !v.isBlank()) return v.trim();
        return null;
    }
}
