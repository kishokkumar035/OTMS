package com.otms.employeeportal.attendance;

import com.otms.employeeportal.location.WorkplaceLocation;
import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(
    name = "attendance_records",
    uniqueConstraints = @UniqueConstraint(name = "uq_tenant_attendance_subject_date", columnNames = {"tenant_id", "subject_type", "subject_id", "attendance_date"})
)
public class PortalAttendanceRecord {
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

    @Column(name = "attendance_date", nullable = false)
    private LocalDate attendanceDate;

    @Column(name = "check_in_time")
    private Instant checkInTime;

    @Column(name = "check_out_time")
    private Instant checkOutTime;

    @Column(name = "total_working_minutes")
    private Integer totalWorkingMinutes = 0;

    @Column(nullable = false, length = 30)
    private String status;

    @Column(name = "gps_verified", nullable = false)
    private boolean gpsVerified = false;

    @Column(name = "verification_status", nullable = false, length = 40)
    private String verificationStatus = "UNVERIFIED";

    @Column(name = "check_in_lat")
    private Double checkInLat;

    @Column(name = "check_in_lng")
    private Double checkInLng;

    @Column(name = "check_in_accuracy_m")
    private Double checkInAccuracyM;

    @Column(name = "check_in_distance_m")
    private Double checkInDistanceM;

    @Column(name = "check_out_lat")
    private Double checkOutLat;

    @Column(name = "check_out_lng")
    private Double checkOutLng;

    @Column(name = "check_out_accuracy_m")
    private Double checkOutAccuracyM;

    @Column(name = "check_out_distance_m")
    private Double checkOutDistanceM;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "location_id")
    private WorkplaceLocation location;

    @Column(nullable = false, length = 20)
    private String source = "GPS";

    @Column(name = "manual_reason", length = 500)
    private String manualReason;

    @Column(name = "modified_by_admin_id", length = 120)
    private String modifiedByAdminId;

    @Column(name = "modified_at")
    private Instant modifiedAt;

    @Column(name = "qr_token_id", length = 120)
    private String qrTokenId;

    @Column(name = "shift_id")
    private Long shiftId;

    @Column(name = "shift_name", length = 80)
    private String shiftName;

    @Column(name = "late_minutes")
    private Integer lateMinutes = 0;

    @Column(name = "overtime_minutes")
    private Integer overtimeMinutes = 0;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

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
    public LocalDate getAttendanceDate() { return attendanceDate; }
    public void setAttendanceDate(LocalDate attendanceDate) { this.attendanceDate = attendanceDate; }
    public Instant getCheckInTime() { return checkInTime; }
    public void setCheckInTime(Instant checkInTime) { this.checkInTime = checkInTime; }
    public Instant getCheckOutTime() { return checkOutTime; }
    public void setCheckOutTime(Instant checkOutTime) { this.checkOutTime = checkOutTime; }
    public Integer getTotalWorkingMinutes() { return totalWorkingMinutes; }
    public void setTotalWorkingMinutes(Integer totalWorkingMinutes) { this.totalWorkingMinutes = totalWorkingMinutes; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public boolean isGpsVerified() { return gpsVerified; }
    public void setGpsVerified(boolean gpsVerified) { this.gpsVerified = gpsVerified; }
    public String getVerificationStatus() { return verificationStatus; }
    public void setVerificationStatus(String verificationStatus) { this.verificationStatus = verificationStatus; }
    public Double getCheckInLat() { return checkInLat; }
    public void setCheckInLat(Double checkInLat) { this.checkInLat = checkInLat; }
    public Double getCheckInLng() { return checkInLng; }
    public void setCheckInLng(Double checkInLng) { this.checkInLng = checkInLng; }
    public Double getCheckInAccuracyM() { return checkInAccuracyM; }
    public void setCheckInAccuracyM(Double checkInAccuracyM) { this.checkInAccuracyM = checkInAccuracyM; }
    public Double getCheckInDistanceM() { return checkInDistanceM; }
    public void setCheckInDistanceM(Double checkInDistanceM) { this.checkInDistanceM = checkInDistanceM; }
    public Double getCheckOutLat() { return checkOutLat; }
    public void setCheckOutLat(Double checkOutLat) { this.checkOutLat = checkOutLat; }
    public Double getCheckOutLng() { return checkOutLng; }
    public void setCheckOutLng(Double checkOutLng) { this.checkOutLng = checkOutLng; }
    public Double getCheckOutAccuracyM() { return checkOutAccuracyM; }
    public void setCheckOutAccuracyM(Double checkOutAccuracyM) { this.checkOutAccuracyM = checkOutAccuracyM; }
    public Double getCheckOutDistanceM() { return checkOutDistanceM; }
    public void setCheckOutDistanceM(Double checkOutDistanceM) { this.checkOutDistanceM = checkOutDistanceM; }
    public WorkplaceLocation getLocation() { return location; }
    public void setLocation(WorkplaceLocation location) { this.location = location; }
    public String getSource() { return source; }
    public void setSource(String source) { this.source = source; }
    public String getManualReason() { return manualReason; }
    public void setManualReason(String manualReason) { this.manualReason = manualReason; }
    public String getModifiedByAdminId() { return modifiedByAdminId; }
    public void setModifiedByAdminId(String modifiedByAdminId) { this.modifiedByAdminId = modifiedByAdminId; }
    public Instant getModifiedAt() { return modifiedAt; }
    public void setModifiedAt(Instant modifiedAt) { this.modifiedAt = modifiedAt; }
    public String getQrTokenId() { return qrTokenId; }
    public void setQrTokenId(String qrTokenId) { this.qrTokenId = qrTokenId; }
    public Long getShiftId() { return shiftId; }
    public void setShiftId(Long shiftId) { this.shiftId = shiftId; }
    public String getShiftName() { return shiftName; }
    public void setShiftName(String shiftName) { this.shiftName = shiftName; }
    public Integer getLateMinutes() { return lateMinutes; }
    public void setLateMinutes(Integer lateMinutes) { this.lateMinutes = lateMinutes; }
    public Integer getOvertimeMinutes() { return overtimeMinutes; }
    public void setOvertimeMinutes(Integer overtimeMinutes) { this.overtimeMinutes = overtimeMinutes; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
