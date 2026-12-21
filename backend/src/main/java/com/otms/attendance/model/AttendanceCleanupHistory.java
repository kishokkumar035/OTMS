package com.otms.attendance.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Document(collection = "attendance_cleanup_history")
public class AttendanceCleanupHistory {
    @Id
    private String id;

    private String tenantId = "TNT-DEFAULT";
    private String adminUserId;
    private String adminUsername;
    private String adminFullName;
    private String deleteMode = "before_date";
    private String deletedFromDate;
    private String deletedToDate;
    private long deletedRows;
    private Instant createdAt = Instant.now();

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getTenantId() { return tenantId; }
    public void setTenantId(String tenantId) { this.tenantId = tenantId; }

    public String getAdminUserId() { return adminUserId; }
    public void setAdminUserId(String adminUserId) { this.adminUserId = adminUserId; }

    public String getAdminUsername() { return adminUsername; }
    public void setAdminUsername(String adminUsername) { this.adminUsername = adminUsername; }

    public String getAdminFullName() { return adminFullName; }
    public void setAdminFullName(String adminFullName) { this.adminFullName = adminFullName; }

    public String getDeleteMode() { return deleteMode; }
    public void setDeleteMode(String deleteMode) { this.deleteMode = deleteMode; }

    public String getDeletedFromDate() { return deletedFromDate; }
    public void setDeletedFromDate(String deletedFromDate) { this.deletedFromDate = deletedFromDate; }

    public String getDeletedToDate() { return deletedToDate; }
    public void setDeletedToDate(String deletedToDate) { this.deletedToDate = deletedToDate; }

    public long getDeletedRows() { return deletedRows; }
    public void setDeletedRows(long deletedRows) { this.deletedRows = deletedRows; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
