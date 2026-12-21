package com.otms.employeeportal.settings;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "company_security_settings")
public class CompanySecuritySettings {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tenant_id", nullable = false, unique = true, length = 60)
    private String tenantId = "TNT-DEFAULT";

    @Column(name = "email_otp_required_for_reset", nullable = false)
    private boolean emailOtpRequiredForReset = true;

    @Column(name = "email_otp_required_for_change", nullable = false)
    private boolean emailOtpRequiredForChange = true;

    @Column(name = "otp_expiry_seconds", nullable = false)
    private int otpExpirySeconds = 300;

    @Column(name = "otp_resend_cooldown_seconds", nullable = false)
    private int otpResendCooldownSeconds = 60;

    @Column(name = "otp_max_attempts", nullable = false)
    private int otpMaxAttempts = 5;

    @Column(name = "otp_rate_limit_per_hour", nullable = false)
    private int otpRateLimitPerHour = 10;

    @Column(name = "qr_login_expiry_seconds", nullable = false)
    private int qrLoginExpirySeconds = 120;

    @Column(name = "qr_attendance_refresh_seconds", nullable = false)
    private int qrAttendanceRefreshSeconds = 60;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getTenantId() { return tenantId; }
    public void setTenantId(String tenantId) { this.tenantId = tenantId; }
    public boolean isEmailOtpRequiredForReset() { return emailOtpRequiredForReset; }
    public void setEmailOtpRequiredForReset(boolean emailOtpRequiredForReset) { this.emailOtpRequiredForReset = emailOtpRequiredForReset; }
    public boolean isEmailOtpRequiredForChange() { return emailOtpRequiredForChange; }
    public void setEmailOtpRequiredForChange(boolean emailOtpRequiredForChange) { this.emailOtpRequiredForChange = emailOtpRequiredForChange; }
    public int getOtpExpirySeconds() { return otpExpirySeconds; }
    public void setOtpExpirySeconds(int otpExpirySeconds) { this.otpExpirySeconds = otpExpirySeconds; }
    public int getOtpResendCooldownSeconds() { return otpResendCooldownSeconds; }
    public void setOtpResendCooldownSeconds(int otpResendCooldownSeconds) { this.otpResendCooldownSeconds = otpResendCooldownSeconds; }
    public int getOtpMaxAttempts() { return otpMaxAttempts; }
    public void setOtpMaxAttempts(int otpMaxAttempts) { this.otpMaxAttempts = otpMaxAttempts; }
    public int getOtpRateLimitPerHour() { return otpRateLimitPerHour; }
    public void setOtpRateLimitPerHour(int otpRateLimitPerHour) { this.otpRateLimitPerHour = otpRateLimitPerHour; }
    public int getQrLoginExpirySeconds() { return qrLoginExpirySeconds; }
    public void setQrLoginExpirySeconds(int qrLoginExpirySeconds) { this.qrLoginExpirySeconds = qrLoginExpirySeconds; }
    public int getQrAttendanceRefreshSeconds() { return qrAttendanceRefreshSeconds; }
    public void setQrAttendanceRefreshSeconds(int qrAttendanceRefreshSeconds) { this.qrAttendanceRefreshSeconds = qrAttendanceRefreshSeconds; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
