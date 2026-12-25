package com.dpdp.consent_orchestrator.entity;

import com.dpdp.consent_orchestrator.enums.ErasureStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;

@Entity
@Table(
        name = "erasure_request",
        indexes = @Index(name = "idx_erasure_user_id", columnList = "user_id"),
        uniqueConstraints = @UniqueConstraint(
                name = "uk_active_erasure_user",
                columnNames = {"active_user_id"}
        )
)
public class ErasureRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false, length = 255)
    private String userId;

    @Column(
            name = "active_user_id",
            columnDefinition = "VARCHAR(255) GENERATED ALWAYS AS (CASE WHEN status IN ('PENDING', 'IN_PROGRESS') THEN user_id END) VIRTUAL",
            insertable = false,
            updatable = false
    )
    private String activeUserId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private ErasureStatus status;

    @Column(length = 1000)
    private String reason;

    @Column(name = "requested_at", nullable = false)
    private Instant requestedAt;

    @Column(name = "processed_at")
    private Instant processedAt;

    protected ErasureRequest() {
        // Required by JPA
    }

    public ErasureRequest(String userId, ErasureStatus status, String reason, Instant requestedAt) {
        this.userId = userId;
        this.status = status;
        this.reason = reason;
        this.requestedAt = requestedAt;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public String getActiveUserId() {
        return activeUserId;
    }

    public ErasureStatus getStatus() {
        return status;
    }

    public void setStatus(ErasureStatus status) {
        this.status = status;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    public Instant getRequestedAt() {
        return requestedAt;
    }

    public void setRequestedAt(Instant requestedAt) {
        this.requestedAt = requestedAt;
    }

    public Instant getProcessedAt() {
        return processedAt;
    }

    public void setProcessedAt(Instant processedAt) {
        this.processedAt = processedAt;
    }
}
