package com.otms.attendance.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Document(collection = "deletion_requests")
public class DeletionRequest {

    public enum Status { PENDING, APPROVED, REJECTED }
    public enum Type   { ACCOUNT_DELETE, ACCOUNT_DEACTIVATE }

    @Id
    private String id;

    @Indexed
    private String requestingUserId;    // admin user who made the request
    private String requestingUsername;
    private String requestingFullName;

    @Indexed
    private String tenantId;
    private String companyName;

    private Type   type   = Type.ACCOUNT_DELETE;
    private Status status = Status.PENDING;

    private String reason;
    private String reviewNote;          // platform owner's note on approve/reject

    private String reviewedByUserId;
    private String reviewedByUsername;

    private Instant createdAt  = Instant.now();
    private Instant reviewedAt;

    public DeletionRequest() {}

    // ── getters / setters ──────────────────────────────────────────
    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getRequestingUserId() { return requestingUserId; }
    public void setRequestingUserId(String v) { this.requestingUserId = v; }

    public String getRequestingUsername() { return requestingUsername; }
    public void setRequestingUsername(String v) { this.requestingUsername = v; }

    public String getRequestingFullName() { return requestingFullName; }
    public void setRequestingFullName(String v) { this.requestingFullName = v; }

    public String getTenantId() { return tenantId; }
    public void setTenantId(String v) { this.tenantId = v; }

    public String getCompanyName() { return companyName; }
    public void setCompanyName(String v) { this.companyName = v; }

    public Type getType() { return type; }
    public void setType(Type v) { this.type = v; }

    public Status getStatus() { return status; }
    public void setStatus(Status v) { this.status = v; }

    public String getReason() { return reason; }
    public void setReason(String v) { this.reason = v; }

    public String getReviewNote() { return reviewNote; }
    public void setReviewNote(String v) { this.reviewNote = v; }

    public String getReviewedByUserId() { return reviewedByUserId; }
    public void setReviewedByUserId(String v) { this.reviewedByUserId = v; }

    public String getReviewedByUsername() { return reviewedByUsername; }
    public void setReviewedByUsername(String v) { this.reviewedByUsername = v; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant v) { this.createdAt = v; }

    public Instant getReviewedAt() { return reviewedAt; }
    public void setReviewedAt(Instant v) { this.reviewedAt = v; }
}
