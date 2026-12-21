package com.otms.employeeportal.shift;

import com.otms.employeeportal.authentication.EmployeeAccount;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "employee_shift_assignments")
public class EmployeeShiftAssignment {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tenant_id", nullable = false, length = 60)
    private String tenantId = "TNT-DEFAULT";

    @OneToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "account_id", nullable = false, unique = true)
    private EmployeeAccount account;

    @Column(name = "employee_code", nullable = false, length = 40)
    private String employeeCode;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "shift_id", nullable = false)
    private WorkShift shift;

    @Column(name = "assigned_by_admin", length = 120)
    private String assignedByAdmin;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getTenantId() { return tenantId; }
    public void setTenantId(String tenantId) { this.tenantId = tenantId; }
    public EmployeeAccount getAccount() { return account; }
    public void setAccount(EmployeeAccount account) { this.account = account; }
    public String getEmployeeCode() { return employeeCode; }
    public void setEmployeeCode(String employeeCode) { this.employeeCode = employeeCode; }
    public WorkShift getShift() { return shift; }
    public void setShift(WorkShift shift) { this.shift = shift; }
    public String getAssignedByAdmin() { return assignedByAdmin; }
    public void setAssignedByAdmin(String assignedByAdmin) { this.assignedByAdmin = assignedByAdmin; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
