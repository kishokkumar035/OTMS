package com.otms.employeeportal.correction;

import com.otms.employeeportal.authentication.EmployeeAccount;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;

import java.sql.Types;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(
    name = "attendance_correction_requests",
    uniqueConstraints = @UniqueConstraint(
        name = "uq_correction_pending",
        columnNames = {"tenant_id", "employee_code", "attendance_date"}
    )
)
public class AttendanceCorrectionRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tenant_id", nullable = false, length = 60)
    private String tenantId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "account_id", nullable = false)
    private EmployeeAccount account;

    @Column(name = "employee_code", nullable = false, length = 40)
    private String employeeCode;

    @Column(name = "external_employee_id", length = 120)
    private String externalEmployeeId;

    @Column(name = "attendance_date", nullable = false)
    private LocalDate attendanceDate;

    @Column(name = "reason", nullable = false, columnDefinition = "TEXT")
    private String reason;

    @Column(name = "requested_check_in", length = 20)
    private String requestedCheckIn;

    @Column(name = "requested_check_out", length = 20)
    private String requestedCheckOut;

    @Column(name = "document_name", length = 255)
    private String documentName;

    @Column(name = "document_content_type", length = 120)
    private String documentContentType;

    @Lob
    @JdbcTypeCode(Types.VARBINARY)
    @Column(name = "document_data")
    private byte[] documentData;

    @Column(name = "current_status", length = 30)
    private String currentStatus;

    @Column(name = "current_check_in")
    private Instant currentCheckIn;

    @Column(name = "current_check_out")
    private Instant currentCheckOut;

    @Column(name = "status", nullable = false, length = 20)
    private String status = "PENDING";

    @Column(name = "admin_remarks", length = 1000)
    private String adminRemarks;

    @Column(name = "reviewed_by_admin_id", length = 120)
    private String reviewedByAdminId;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "approved_check_in")
    private Instant approvedCheckIn;

    @Column(name = "approved_check_out")
    private Instant approvedCheckOut;

    @Column(name = "approved_status", length = 30)
    private String approvedStatus;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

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

    public String getExternalEmployeeId() { return externalEmployeeId; }
    public void setExternalEmployeeId(String externalEmployeeId) { this.externalEmployeeId = externalEmployeeId; }

    public LocalDate getAttendanceDate() { return attendanceDate; }
    public void setAttendanceDate(LocalDate attendanceDate) { this.attendanceDate = attendanceDate; }

    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }

    public String getRequestedCheckIn() { return requestedCheckIn; }
    public void setRequestedCheckIn(String requestedCheckIn) { this.requestedCheckIn = requestedCheckIn; }

    public String getRequestedCheckOut() { return requestedCheckOut; }
    public void setRequestedCheckOut(String requestedCheckOut) { this.requestedCheckOut = requestedCheckOut; }

    public String getDocumentName() { return documentName; }
    public void setDocumentName(String documentName) { this.documentName = documentName; }

    public String getDocumentContentType() { return documentContentType; }
    public void setDocumentContentType(String documentContentType) { this.documentContentType = documentContentType; }

    public byte[] getDocumentData() { return documentData; }
    public void setDocumentData(byte[] documentData) { this.documentData = documentData; }

    public String getCurrentStatus() { return currentStatus; }
    public void setCurrentStatus(String currentStatus) { this.currentStatus = currentStatus; }

    public Instant getCurrentCheckIn() { return currentCheckIn; }
    public void setCurrentCheckIn(Instant currentCheckIn) { this.currentCheckIn = currentCheckIn; }

    public Instant getCurrentCheckOut() { return currentCheckOut; }
    public void setCurrentCheckOut(Instant currentCheckOut) { this.currentCheckOut = currentCheckOut; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public String getAdminRemarks() { return adminRemarks; }
    public void setAdminRemarks(String adminRemarks) { this.adminRemarks = adminRemarks; }

    public String getReviewedByAdminId() { return reviewedByAdminId; }
    public void setReviewedByAdminId(String reviewedByAdminId) { this.reviewedByAdminId = reviewedByAdminId; }

    public Instant getReviewedAt() { return reviewedAt; }
    public void setReviewedAt(Instant reviewedAt) { this.reviewedAt = reviewedAt; }

    public Instant getApprovedCheckIn() { return approvedCheckIn; }
    public void setApprovedCheckIn(Instant approvedCheckIn) { this.approvedCheckIn = approvedCheckIn; }

    public Instant getApprovedCheckOut() { return approvedCheckOut; }
    public void setApprovedCheckOut(Instant approvedCheckOut) { this.approvedCheckOut = approvedCheckOut; }

    public String getApprovedStatus() { return approvedStatus; }
    public void setApprovedStatus(String approvedStatus) { this.approvedStatus = approvedStatus; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
