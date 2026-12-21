package com.otms.employeeportal.settings;

import com.otms.employeeportal.database.OtmsExistingDbService;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.Properties;

@Service
public class EmailDispatchService {

    private static final Logger log = LoggerFactory.getLogger(EmailDispatchService.class);

    public record DeliveryResult(boolean sent, String status, String error) {}

    private final TenantSettingsService settingsService;
    private final Environment env;

    public EmailDispatchService(TenantSettingsService settingsService, Environment env) {
        this.settingsService = settingsService;
        this.env = env;
    }

    public DeliveryResult sendEmail(String tenantId, String toEmail, String subject, String htmlOrTextBody, boolean isHtml) {
        if (toEmail == null || toEmail.isBlank()) {
            return new DeliveryResult(false, "SKIPPED", "Recipient email address is missing.");
        }
        String tid = OtmsExistingDbService.normalizeTenant(tenantId);
        CompanyNotificationSettings cfg = settingsService.getOrCreateNotificationSettings(tid);
        if (!cfg.isEmailEnabled()) {
            return new DeliveryResult(false, "SKIPPED", "Email notifications are disabled for this company.");
        }

        String host = firstNonBlank(cfg.getSmtpHost(), env.getProperty("OTMS_SMTP_HOST"), env.getProperty("spring.mail.host"));
        String username = firstNonBlank(cfg.getSmtpUsername(), env.getProperty("OTMS_SMTP_USERNAME"), env.getProperty("spring.mail.username"));
        String password = firstNonBlank(settingsService.decryptSmtpPassword(cfg), env.getProperty("OTMS_SMTP_PASSWORD"), env.getProperty("spring.mail.password"));
        Integer port = cfg.getSmtpPort() != null ? cfg.getSmtpPort() : env.getProperty("OTMS_SMTP_PORT", Integer.class, 587);
        String fromEmail = firstNonBlank(cfg.getFromEmail(), username, env.getProperty("OTMS_SMTP_FROM"), "no-reply@otms.local");
        String fromName = firstNonBlank(cfg.getFromName(), "OTMS Notification Service");

        if (host == null || host.isBlank()) {
            log.info("Email delivery skipped (SMTP host not configured for tenant {}): to={}, subject={}", tid, maskEmail(toEmail), subject);
            return new DeliveryResult(false, "SKIPPED", "SMTP host is not configured.");
        }

        try {
            JavaMailSenderImpl sender = new JavaMailSenderImpl();
            sender.setHost(host);
            sender.setPort(port != null ? port : 587);
            if (username != null && !username.isBlank()) sender.setUsername(username);
            if (password != null && !password.isBlank()) sender.setPassword(password);
            sender.setDefaultEncoding(StandardCharsets.UTF_8.name());

            Properties props = sender.getJavaMailProperties();
            props.put("mail.transport.protocol", "smtp");
            props.put("mail.smtp.auth", String.valueOf(username != null && !username.isBlank()));
            props.put("mail.smtp.starttls.enable", String.valueOf(cfg.isUseTls()));
            props.put("mail.smtp.ssl.enable", String.valueOf(cfg.isUseSsl()));
            props.put("mail.smtp.connectiontimeout", "8000");
            props.put("mail.smtp.timeout", "8000");
            props.put("mail.smtp.writetimeout", "8000");

            MimeMessage message = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, false, StandardCharsets.UTF_8.name());
            helper.setFrom(new InternetAddress(fromEmail, fromName));
            helper.setTo(toEmail.trim());
            helper.setSubject(subject);
            helper.setText(htmlOrTextBody, isHtml);

            sender.send(message);
            log.info("Email sent successfully for tenant {} to {} (subject={})", tid, maskEmail(toEmail), subject);
            return new DeliveryResult(true, "SENT", null);
        } catch (Exception ex) {
            log.warn("Email delivery failed for tenant {} to {}: {}", tid, maskEmail(toEmail), ex.getMessage());
            return new DeliveryResult(false, "FAILED", ex.getMessage());
        }
    }

    public static String maskEmail(String email) {
        if (email == null || !email.contains("@")) return "***";
        String[] parts = email.split("@", 2);
        String local = parts[0];
        String prefix = local.length() <= 2 ? local.substring(0, 1) : local.substring(0, 2);
        return prefix + "***@" + parts[1];
    }

    private static String firstNonBlank(String... values) {
        for (String v : values) {
            if (v != null && !v.isBlank()) return v.trim();
        }
        return null;
    }
}
