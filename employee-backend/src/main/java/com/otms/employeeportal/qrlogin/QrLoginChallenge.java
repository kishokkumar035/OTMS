package com.otms.employeeportal.qrlogin;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "qr_login_challenges")
public class QrLoginChallenge {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "challenge_id", nullable = false, unique = true, length = 100)
    private String challengeId;

    @Column(name = "poll_secret_hash", nullable = false, length = 255)
    private String pollSecretHash;

    @Column(name = "qr_token_hash", nullable = false, unique = true, length = 255)
    private String qrTokenHash;

    @Column(name = "portal_type", nullable = false, length = 20)
    private String portalType;

    @Column(nullable = false, length = 20)
    private String status = "PENDING";

    @Column(name = "approved_tenant_id", length = 60)
    private String approvedTenantId;

    @Column(name = "approved_subject_id", length = 120)
    private String approvedSubjectId;

    @Column(name = "approved_role", length = 40)
    private String approvedRole;

    @Column(name = "issued_payload_json", columnDefinition = "TEXT")
    private String issuedPayloadJson;

    @Column(name = "requester_ip", length = 80)
    private String requesterIp;

    @Column(name = "requester_ua", length = 400)
    private String requesterUa;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getChallengeId() { return challengeId; }
    public void setChallengeId(String challengeId) { this.challengeId = challengeId; }
    public String getPollSecretHash() { return pollSecretHash; }
    public void setPollSecretHash(String pollSecretHash) { this.pollSecretHash = pollSecretHash; }
    public String getQrTokenHash() { return qrTokenHash; }
    public void setQrTokenHash(String qrTokenHash) { this.qrTokenHash = qrTokenHash; }
    public String getPortalType() { return portalType; }
    public void setPortalType(String portalType) { this.portalType = portalType; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getApprovedTenantId() { return approvedTenantId; }
    public void setApprovedTenantId(String approvedTenantId) { this.approvedTenantId = approvedTenantId; }
    public String getApprovedSubjectId() { return approvedSubjectId; }
    public void setApprovedSubjectId(String approvedSubjectId) { this.approvedSubjectId = approvedSubjectId; }
    public String getApprovedRole() { return approvedRole; }
    public void setApprovedRole(String approvedRole) { this.approvedRole = approvedRole; }
    public String getIssuedPayloadJson() { return issuedPayloadJson; }
    public void setIssuedPayloadJson(String issuedPayloadJson) { this.issuedPayloadJson = issuedPayloadJson; }
    public String getRequesterIp() { return requesterIp; }
    public void setRequesterIp(String requesterIp) { this.requesterIp = requesterIp; }
    public String getRequesterUa() { return requesterUa; }
    public void setRequesterUa(String requesterUa) { this.requesterUa = requesterUa; }
    public Instant getExpiresAt() { return expiresAt; }
    public void setExpiresAt(Instant expiresAt) { this.expiresAt = expiresAt; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
