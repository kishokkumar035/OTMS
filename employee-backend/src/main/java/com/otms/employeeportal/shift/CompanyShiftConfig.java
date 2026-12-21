package com.otms.employeeportal.shift;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "company_shift_configs")
public class CompanyShiftConfig {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tenant_id", nullable = false, unique = true, length = 60)
    private String tenantId = "TNT-DEFAULT";

    @Column(nullable = false, length = 80)
    private String timezone = "Asia/Kolkata";

    @Column(name = "working_days", nullable = false, length = 100)
    private String workingDays = "MON,TUE,WED,THU,FRI,SAT";

    @Column(name = "weekly_offs", nullable = false, length = 100)
    private String weeklyOffs = "SUN";

    @Column(columnDefinition = "TEXT", nullable = false)
    private String holidays = "";

    @Column(name = "late_grace_minutes", nullable = false)
    private int lateGraceMinutes = 15;

    @Column(name = "overtime_grace_minutes", nullable = false)
    private int overtimeGraceMinutes = 30;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getTenantId() { return tenantId; }
    public void setTenantId(String tenantId) { this.tenantId = tenantId; }
    public String getTimezone() { return timezone; }
    public void setTimezone(String timezone) { this.timezone = timezone; }
    public String getWorkingDays() { return workingDays; }
    public void setWorkingDays(String workingDays) { this.workingDays = workingDays; }
    public String getWeeklyOffs() { return weeklyOffs; }
    public void setWeeklyOffs(String weeklyOffs) { this.weeklyOffs = weeklyOffs; }
    public String getHolidays() { return holidays; }
    public void setHolidays(String holidays) { this.holidays = holidays; }
    public int getLateGraceMinutes() { return lateGraceMinutes; }
    public void setLateGraceMinutes(int lateGraceMinutes) { this.lateGraceMinutes = lateGraceMinutes; }
    public int getOvertimeGraceMinutes() { return overtimeGraceMinutes; }
    public void setOvertimeGraceMinutes(int overtimeGraceMinutes) { this.overtimeGraceMinutes = overtimeGraceMinutes; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
