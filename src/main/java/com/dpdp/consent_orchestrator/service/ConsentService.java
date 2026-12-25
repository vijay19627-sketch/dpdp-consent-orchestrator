package com.dpdp.consent_orchestrator.service;

import com.dpdp.consent_orchestrator.dto.ConsentAuditVerificationResponse;
import com.dpdp.consent_orchestrator.dto.ConsentCheckResponse;
import com.dpdp.consent_orchestrator.dto.ConsentGrantRequest;
import com.dpdp.consent_orchestrator.dto.ConsentResponse;
import com.dpdp.consent_orchestrator.dto.ConsentWithdrawRequest;
import com.dpdp.consent_orchestrator.entity.ConsentRecord;
import com.dpdp.consent_orchestrator.enums.ConsentPurpose;
import com.dpdp.consent_orchestrator.enums.ConsentStatus;
import com.dpdp.consent_orchestrator.repository.ConsentRecordRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ConsentService {

    public static final String GENESIS_HASH = "0".repeat(64);

    private final ConsentRecordRepository consentRecordRepository;

    public ConsentService(ConsentRecordRepository consentRecordRepository) {
        this.consentRecordRepository = consentRecordRepository;
    }

    @Transactional
    public ConsentResponse grantConsent(ConsentGrantRequest request) {
        return recordConsent(request.userId(), request.purpose(), ConsentStatus.GRANTED, request.policyVersion());
    }

    @Transactional
    public ConsentResponse withdrawConsent(ConsentWithdrawRequest request) {
        return recordConsent(request.userId(), request.purpose(), ConsentStatus.WITHDRAWN, request.policyVersion());
    }

    @Transactional(readOnly = true)
    public List<ConsentResponse> getConsentHistory(String userId) {
        return consentRecordRepository.findByUserIdOrderByCreatedAtAscIdAsc(userId)
                .stream()
                .map(ConsentResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public ConsentCheckResponse checkConsent(String userId, ConsentPurpose purpose) {
        boolean hasConsent = consentRecordRepository
                .findTopByUserIdAndPurposeOrderByCreatedAtDescIdDesc(userId, purpose)
                .map(record -> record.getStatus() == ConsentStatus.GRANTED)
                .orElse(false);
        return new ConsentCheckResponse(userId, purpose, hasConsent);
    }

    @Transactional(readOnly = true)
    public ConsentAuditVerificationResponse verifyConsentAuditTrail(String userId) {
        List<ConsentRecord> records = consentRecordRepository.findByUserIdOrderByCreatedAtAscIdAsc(userId);
        String expectedPreviousHash = GENESIS_HASH;

        for (ConsentRecord record : records) {
            if (!expectedPreviousHash.equals(record.getPreviousHash())) {
                return new ConsentAuditVerificationResponse(
                        userId,
                        false,
                        records.size(),
                        record.getId(),
                        "Broken hash chain: previousHash mismatch at record id " + record.getId()
                );
            }

            String expectedAuditHash = calculateAuditHash(
                    record.getUserId(),
                    record.getPurpose(),
                    record.getStatus(),
                    record.getPolicyVersion(),
                    record.getCreatedAt(),
                    record.getPreviousHash()
            );

            if (!expectedAuditHash.equals(record.getAuditHash())) {
                return new ConsentAuditVerificationResponse(
                        userId,
                        false,
                        records.size(),
                        record.getId(),
                        "Tamper detected: auditHash mismatch at record id " + record.getId()
                );
            }

            expectedPreviousHash = record.getAuditHash();
        }

        return new ConsentAuditVerificationResponse(
                userId,
                true,
                records.size(),
                null,
                "Audit hash chain verified"
        );
    }

    @Transactional
    public int backfillLegacyAuditHashes() {
        List<String> userIds = consentRecordRepository.findDistinctUserIdsWithMissingAuditHashes();
        int updatedCount = 0;

        for (String userId : userIds) {
            updatedCount += backfillUserLegacyRecords(userId);
        }

        return updatedCount;
    }

    private int backfillUserLegacyRecords(String userId) {
        List<ConsentRecord> records = consentRecordRepository.findByUserIdForUpdate(userId);
        String expectedPreviousHash = GENESIS_HASH;
        int updatedCount = 0;

        for (ConsentRecord record : records) {
            boolean missingHashes = (record.getPreviousHash() == null || record.getPreviousHash().isEmpty())
                    && (record.getAuditHash() == null || record.getAuditHash().isEmpty());
            if (missingHashes) {
                String auditHash = calculateAuditHash(
                        record.getUserId(),
                        record.getPurpose(),
                        record.getStatus(),
                        record.getPolicyVersion(),
                        record.getCreatedAt(),
                        expectedPreviousHash
                );
                updatedCount += consentRecordRepository.backfillAuditHashes(
                        record.getId(),
                        expectedPreviousHash,
                        auditHash
                );
                expectedPreviousHash = auditHash;
            } else if (record.getAuditHash() != null) {
                // Leave already-hashed records untouched so verification still detects any tampering
                expectedPreviousHash = record.getAuditHash();
            }
        }

        return updatedCount;
    }

    private ConsentResponse recordConsent(
            String userId,
            ConsentPurpose purpose,
            ConsentStatus status,
            String policyVersion
    ) {
        // Pessimistic write lock + unique(user_id, previous_hash) prevents concurrent chain forks
        String previousHash = consentRecordRepository.findTopByUserIdOrderByCreatedAtDescIdDesc(userId)
                .map(ConsentRecord::getAuditHash)
                .orElse(GENESIS_HASH);

        Instant createdAt = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        String auditHash = calculateAuditHash(userId, purpose, status, policyVersion, createdAt, previousHash);

        // Append-only: every consent event inserts a new record without modifying prior history
        ConsentRecord record = new ConsentRecord(
                userId,
                purpose,
                status,
                policyVersion,
                createdAt,
                previousHash,
                auditHash
        );
        ConsentRecord saved = consentRecordRepository.save(record);
        return ConsentResponse.from(saved);
    }

    static String calculateAuditHash(
            String userId,
            ConsentPurpose purpose,
            ConsentStatus status,
            String policyVersion,
            Instant createdAt,
            String previousHash
    ) {
        String payload = String.join(
                "|",
                userId,
                purpose.name(),
                status.name(),
                policyVersion,
                createdAt.toString(),
                previousHash
        );
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashBytes = digest.digest(payload.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hashBytes);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm not available", ex);
        }
    }
}
