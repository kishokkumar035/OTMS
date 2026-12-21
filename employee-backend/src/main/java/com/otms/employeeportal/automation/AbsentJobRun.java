package com.otms.employeeportal.automation;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(
    name = "absent_job_runs",
    uniqueConstraints = @UniqueConstraint(
        name = "uq_absent_job_run",
        columnNames = {"tenant_id", "run_date"}
    )
)
public class AbsentJobRun {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tenant_id", nullable = false, length = 60)
    private String tenantId;

    @Column(name = "run_date", nullable = false)
    private LocalDate runDate;

    @Column(name = "processed_at", nullable = false)
    private Instant processedAt = Instant.now();

    @Column(name = "employees_processed", nullable = false)
    private int employeesProcessed = 0;

    @Column(name = "absent_marked", nullable = false)
    private int absentMarked = 0;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getTenantId() { return tenantId; }
    public void setTenantId(String tenantId) { this.tenantId = tenantId; }

    public LocalDate getRunDate() { return runDate; }
    public void setRunDate(LocalDate runDate) { this.runDate = runDate; }

    public Instant getProcessedAt() { return processedAt; }
    public void setProcessedAt(Instant processedAt) { this.processedAt = processedAt; }

    public int getEmployeesProcessed() { return employeesProcessed; }
    public void setEmployeesProcessed(int employeesProcessed) { this.employeesProcessed = employeesProcessed; }

    public int getAbsentMarked() { return absentMarked; }
    public void setAbsentMarked(int absentMarked) { this.absentMarked = absentMarked; }
}
