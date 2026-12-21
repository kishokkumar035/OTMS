package com.otms.attendance.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

@Document(collection = "company_settings")
public class CompanySettings {
    @Id
    private String id = "default";

    private String tenantId = "TNT-DEFAULT";
    private String companyName = "OTMS";
    private String companyTagline = "Office Time Management System";
    private String address = "OTMS Tech Park, Innovation Hub";
    private String phone = "";
    private String email = "";
    private String workStartTime = "09:30:00";
    private String workEndTime = "18:30:00";
    private String developedBy = "OTMS Engineering";
    private String appVersion = "v2.0.0";

    @JsonIgnore
    private String kioskPinHash;

    private String smtpHost;
    private Integer smtpPort = 587;
    private String smtpUsername;
    @JsonIgnore
    private String smtpPasswordEnc;
    private String fromEmail;
    private String fromName;
    private boolean smtpUseTls = true;
    private boolean smtpUseSsl = false;
    private boolean emailOtpRequiredForReset = true;
    private boolean emailOtpRequiredForChange = true;
    private int otpExpirySeconds = 300;
    private int otpResendCooldownSeconds = 60;
    private int otpMaxAttempts = 5;

    public boolean isKioskPinConfigured() {
        return kioskPinHash != null && !kioskPinHash.isBlank();
    }

    public boolean isSmtpPasswordConfigured() {
        return smtpPasswordEnc != null && !smtpPasswordEnc.isBlank();
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getTenantId() { return tenantId; }
    public void setTenantId(String tenantId) { this.tenantId = tenantId; }

    public String getCompanyName() { return companyName; }
    public void setCompanyName(String companyName) { this.companyName = companyName; }

    public String getCompanyTagline() { return companyTagline; }
    public void setCompanyTagline(String companyTagline) { this.companyTagline = companyTagline; }

    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }

    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getWorkStartTime() { return workStartTime; }
    public void setWorkStartTime(String workStartTime) { this.workStartTime = workStartTime; }

    public String getWorkEndTime() { return workEndTime; }
    public void setWorkEndTime(String workEndTime) { this.workEndTime = workEndTime; }

    public String getDevelopedBy() { return developedBy; }
    public void setDevelopedBy(String developedBy) { this.developedBy = developedBy; }

    public String getAppVersion() { return appVersion; }
    public void setAppVersion(String appVersion) { this.appVersion = appVersion; }

    public String getKioskPinHash() { return kioskPinHash; }
    public void setKioskPinHash(String kioskPinHash) { this.kioskPinHash = kioskPinHash; }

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
    public boolean isSmtpUseTls() { return smtpUseTls; }
    public void setSmtpUseTls(boolean smtpUseTls) { this.smtpUseTls = smtpUseTls; }
    public boolean isSmtpUseSsl() { return smtpUseSsl; }
    public void setSmtpUseSsl(boolean smtpUseSsl) { this.smtpUseSsl = smtpUseSsl; }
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
}
