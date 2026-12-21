package com.otms.employeeportal.location;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(
    name = "employee_workplace_assignments",
    uniqueConstraints = @UniqueConstraint(name = "uq_tenant_subject_assignment", columnNames = {"tenant_id", "subject_type", "subject_id"})
)
public class EmployeeWorkplaceAssignment {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tenant_id", nullable = false, length = 60)
    private String tenantId = "TNT-DEFAULT";

    @Column(name = "subject_type", nullable = false, length = 20)
    private String subjectType = "EMPLOYEE";

    @Column(name = "subject_id", nullable = false, length = 120)
    private String subjectId;

    @Column(name = "external_employee_id", length = 120)
    private String externalEmployeeId;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "location_id", nullable = false)
    private WorkplaceLocation location;

    @Column(name = "assigned_by_admin_id", length = 120)
    private String assignedByAdminId;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "assigned_at", nullable = false)
    private Instant assignedAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getTenantId() { return tenantId; }
    public void setTenantId(String tenantId) { this.tenantId = tenantId; }
    public String getSubjectType() { return subjectType; }
    public void setSubjectType(String subjectType) { this.subjectType = subjectType; }
    public String getSubjectId() { return subjectId; }
    public void setSubjectId(String subjectId) { this.subjectId = subjectId; }
    public String getExternalEmployeeId() { return externalEmployeeId; }
    public void setExternalEmployeeId(String externalEmployeeId) { this.externalEmployeeId = externalEmployeeId; }
    public WorkplaceLocation getLocation() { return location; }
    public void setLocation(WorkplaceLocation location) { this.location = location; }
    public String getAssignedByAdminId() { return assignedByAdminId; }
    public void setAssignedByAdminId(String assignedByAdminId) { this.assignedByAdminId = assignedByAdminId; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public Instant getAssignedAt() { return assignedAt; }
    public void setAssignedAt(Instant assignedAt) { this.assignedAt = assignedAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
