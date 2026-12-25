package com.dpdp.consent_orchestrator.entity;

import com.dpdp.consent_orchestrator.enums.ConsentPurpose;
import com.dpdp.consent_orchestrator.enums.ConsentStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Entity
@Table(
        name = "consent_records",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_consent_user_prev_hash",
                columnNames = {"user_id", "previous_hash"}
        )
)
public class ConsentRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private String userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 32)
    private ConsentPurpose purpose;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 32)
    private ConsentStatus status;

    @Column(nullable = false, updatable = false, length = 64)
    private String policyVersion;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "previous_hash", nullable = false, updatable = false, length = 64)
    private String previousHash;

    @Column(name = "audit_hash", nullable = false, updatable = false, length = 64)
    private String auditHash;

    protected ConsentRecord() {
        // Required by JPA
    }

    public ConsentRecord(
            String userId,
            ConsentPurpose purpose,
            ConsentStatus status,
            String policyVersion,
            Instant createdAt,
            String previousHash,
            String auditHash
    ) {
        this.userId = userId;
        this.purpose = purpose;
        this.status = status;
        this.policyVersion = policyVersion;
        this.createdAt = createdAt;
        this.previousHash = previousHash;
        this.auditHash = auditHash;
    }

    @PrePersist
    void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        }
    }

    public Long getId() {
        return id;
    }

    public String getUserId() {
        return userId;
    }

    public ConsentPurpose getPurpose() {
        return purpose;
    }

    public ConsentStatus getStatus() {
        return status;
    }

    public String getPolicyVersion() {
        return policyVersion;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public String getPreviousHash() {
        return previousHash;
    }

    public String getAuditHash() {
        return auditHash;
    }
}
