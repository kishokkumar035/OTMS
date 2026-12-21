package com.otms.employeeportal.employee;

import com.otms.employeeportal.authentication.EmployeeAccount;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "employee_preferences")
public class EmployeePreference {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "account_id", nullable = false, unique = true)
    private EmployeeAccount account;

    @Column(nullable = false, length = 20)
    private String theme = "dark";

    @Column(name = "email_notifications", nullable = false)
    private boolean emailNotifications = true;

    @Column(name = "portal_notifications", nullable = false)
    private boolean portalNotifications = true;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public EmployeeAccount getAccount() { return account; }
    public void setAccount(EmployeeAccount account) { this.account = account; }
    public String getTheme() { return theme; }
    public void setTheme(String theme) { this.theme = theme; }
    public boolean isEmailNotifications() { return emailNotifications; }
    public void setEmailNotifications(boolean emailNotifications) { this.emailNotifications = emailNotifications; }
    public boolean isPortalNotifications() { return portalNotifications; }
    public void setPortalNotifications(boolean portalNotifications) { this.portalNotifications = portalNotifications; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
