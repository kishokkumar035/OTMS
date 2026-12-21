package com.otms.employeeportal.audit;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "attendance_audit_logs")
public class AttendanceAuditLog {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tenant_id", nullable = false, length = 60)
    private String tenantId = "TNT-DEFAULT";

    @Column(name = "attendance_record_id")
    private Long attendanceRecordId;

    @Column(name = "subject_type", nullable = false, length = 20)
    private String subjectType = "EMPLOYEE";

    @Column(name = "subject_id", nullable = false, length = 120)
    private String subjectId;

    @Column(name = "attendance_date")
    private LocalDate attendanceDate;

    @Column(name = "action_type", nullable = false, length = 50)
    private String actionType;

    @Column(name = "previous_status", length = 30)
    private String previousStatus;

    @Column(name = "new_status", length = 30)
    private String newStatus;

    @Column(name = "previous_check_in")
    private Instant previousCheckIn;

    @Column(name = "new_check_in")
    private Instant newCheckIn;

    @Column(name = "previous_check_out")
    private Instant previousCheckOut;

    @Column(name = "new_check_out")
    private Instant newCheckOut;

    @Column(length = 500)
    private String reason;

    @Column(name = "actor_id", nullable = false, length = 120)
    private String actorId;

    @Column(name = "actor_role", nullable = false, length = 30)
    private String actorRole;

    private Double latitude;
    private Double longitude;

    @Column(name = "accuracy_m")
    private Double accuracyM;

    @Column(name = "distance_m")
    private Double distanceM;

    @Column(name = "ip_address", length = 80)
    private String ipAddress;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getTenantId() { return tenantId; }
    public void setTenantId(String tenantId) { this.tenantId = tenantId; }
    public Long getAttendanceRecordId() { return attendanceRecordId; }
    public void setAttendanceRecordId(Long attendanceRecordId) { this.attendanceRecordId = attendanceRecordId; }
    public String getSubjectType() { return subjectType; }
    public void setSubjectType(String subjectType) { this.subjectType = subjectType; }
    public String getSubjectId() { return subjectId; }
    public void setSubjectId(String subjectId) { this.subjectId = subjectId; }
    public LocalDate getAttendanceDate() { return attendanceDate; }
    public void setAttendanceDate(LocalDate attendanceDate) { this.attendanceDate = attendanceDate; }
    public String getActionType() { return actionType; }
    public void setActionType(String actionType) { this.actionType = actionType; }
    public String getPreviousStatus() { return previousStatus; }
    public void setPreviousStatus(String previousStatus) { this.previousStatus = previousStatus; }
    public String getNewStatus() { return newStatus; }
    public void setNewStatus(String newStatus) { this.newStatus = newStatus; }
    public Instant getPreviousCheckIn() { return previousCheckIn; }
    public void setPreviousCheckIn(Instant previousCheckIn) { this.previousCheckIn = previousCheckIn; }
    public Instant getNewCheckIn() { return newCheckIn; }
    public void setNewCheckIn(Instant newCheckIn) { this.newCheckIn = newCheckIn; }
    public Instant getPreviousCheckOut() { return previousCheckOut; }
    public void setPreviousCheckOut(Instant previousCheckOut) { this.previousCheckOut = previousCheckOut; }
    public Instant getNewCheckOut() { return newCheckOut; }
    public void setNewCheckOut(Instant newCheckOut) { this.newCheckOut = newCheckOut; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
    public String getActorId() { return actorId; }
    public void setActorId(String actorId) { this.actorId = actorId; }
    public String getActorRole() { return actorRole; }
    public void setActorRole(String actorRole) { this.actorRole = actorRole; }
    public Double getLatitude() { return latitude; }
    public void setLatitude(Double latitude) { this.latitude = latitude; }
    public Double getLongitude() { return longitude; }
    public void setLongitude(Double longitude) { this.longitude = longitude; }
    public Double getAccuracyM() { return accuracyM; }
    public void setAccuracyM(Double accuracyM) { this.accuracyM = accuracyM; }
    public Double getDistanceM() { return distanceM; }
    public void setDistanceM(Double distanceM) { this.distanceM = distanceM; }
    public String getIpAddress() { return ipAddress; }
    public void setIpAddress(String ipAddress) { this.ipAddress = ipAddress; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
