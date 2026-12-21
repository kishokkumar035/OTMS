package com.otms.employeeportal.settings;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "company_notification_settings")
public class CompanyNotificationSettings {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tenant_id", nullable = false, unique = true, length = 60)
    private String tenantId = "TNT-DEFAULT";

    @Column(name = "email_enabled", nullable = false)
    private boolean emailEnabled = true;

    @Column(name = "reminders_enabled", nullable = false)
    private boolean remindersEnabled = true;

    @Column(name = "before_start_minutes", nullable = false)
    private int beforeStartMinutes = 15;

    @Column(name = "before_end_minutes", nullable = false)
    private int beforeEndMinutes = 15;

    @Column(name = "leave_emails_enabled", nullable = false)
    private boolean leaveEmailsEnabled = true;

    @Column(name = "attendance_emails_enabled", nullable = false)
    private boolean attendanceEmailsEnabled = true;

    @Column(name = "registration_emails_enabled", nullable = false)
    private boolean registrationEmailsEnabled = true;

    @Column(name = "provider_preset", nullable = false, length = 40)
    private String providerPreset = "GMAIL";

    @Column(name = "smtp_host", length = 160)
    private String smtpHost;

    @Column(name = "smtp_port")
    private Integer smtpPort = 587;

    @Column(name = "smtp_username", length = 160)
    private String smtpUsername;

    @Column(name = "smtp_password_enc", length = 500)
    private String smtpPasswordEnc;

    @Column(name = "from_email", length = 160)
    private String fromEmail;

    @Column(name = "from_name", length = 160)
    private String fromName;

    @Column(name = "use_tls", nullable = false)
    private boolean useTls = true;

    @Column(name = "use_ssl", nullable = false)
    private boolean useSsl = false;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getTenantId() { return tenantId; }
    public void setTenantId(String tenantId) { this.tenantId = tenantId; }
    public boolean isEmailEnabled() { return emailEnabled; }
    public void setEmailEnabled(boolean emailEnabled) { this.emailEnabled = emailEnabled; }
    public boolean isRemindersEnabled() { return remindersEnabled; }
    public void setRemindersEnabled(boolean remindersEnabled) { this.remindersEnabled = remindersEnabled; }
    public int getBeforeStartMinutes() { return beforeStartMinutes; }
    public void setBeforeStartMinutes(int beforeStartMinutes) { this.beforeStartMinutes = beforeStartMinutes; }
    public int getBeforeEndMinutes() { return beforeEndMinutes; }
    public void setBeforeEndMinutes(int beforeEndMinutes) { this.beforeEndMinutes = beforeEndMinutes; }
    public boolean isLeaveEmailsEnabled() { return leaveEmailsEnabled; }
    public void setLeaveEmailsEnabled(boolean leaveEmailsEnabled) { this.leaveEmailsEnabled = leaveEmailsEnabled; }
    public boolean isAttendanceEmailsEnabled() { return attendanceEmailsEnabled; }
    public void setAttendanceEmailsEnabled(boolean attendanceEmailsEnabled) { this.attendanceEmailsEnabled = attendanceEmailsEnabled; }
    public boolean isRegistrationEmailsEnabled() { return registrationEmailsEnabled; }
    public void setRegistrationEmailsEnabled(boolean registrationEmailsEnabled) { this.registrationEmailsEnabled = registrationEmailsEnabled; }
    public String getProviderPreset() { return providerPreset; }
    public void setProviderPreset(String providerPreset) { this.providerPreset = providerPreset; }
    public String getSmtpHost() { return smtpHost; }
    public void setSmtpHost(String smtpHost) { this.smtpHost = smtpHost; }
    public Integer getSmtpPort() { return smtpPort; }
    public void setSmtpPort(Integer smtpPort) { this.smtpPort = smtpPort; }
    public String getSmtpUsername() { return smtpUsername; }
    public void setSmtpUsername(String smtpUsername) { this.smtpUsername = smtpUsername; }
    public String getSmtpPasswordEnc() { return smtpPasswordEnc; }
    public void setSmtpPasswordEnc(String smtpPasswordEnc) { this.smtpPasswordEnc = smtpPasswordEnc; }
    public String getFromEmail() { return fromEmail; }
    public void setFromEmail(String fromEmail) { this.fromEmail = fromEmail; }
    public String getFromName() { return fromName; }
    public void setFromName(String fromName) { this.fromName = fromName; }
    public boolean isUseTls() { return useTls; }
    public void setUseTls(boolean useTls) { this.useTls = useTls; }
    public boolean isUseSsl() { return useSsl; }
    public void setUseSsl(boolean useSsl) { this.useSsl = useSsl; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
