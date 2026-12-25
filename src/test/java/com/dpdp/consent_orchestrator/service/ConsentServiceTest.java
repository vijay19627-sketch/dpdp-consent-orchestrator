package com.dpdp.consent_orchestrator.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.dpdp.consent_orchestrator.dto.ConsentAuditVerificationResponse;
import com.dpdp.consent_orchestrator.dto.ConsentCheckResponse;
import com.dpdp.consent_orchestrator.dto.ConsentGrantRequest;
import com.dpdp.consent_orchestrator.dto.ConsentResponse;
import com.dpdp.consent_orchestrator.dto.ConsentWithdrawRequest;
import com.dpdp.consent_orchestrator.entity.ConsentRecord;
import com.dpdp.consent_orchestrator.enums.ConsentPurpose;
import com.dpdp.consent_orchestrator.enums.ConsentStatus;
import com.dpdp.consent_orchestrator.repository.ConsentRecordRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class ConsentServiceTest {

    @Mock
    private ConsentRecordRepository consentRecordRepository;

    @InjectMocks
    private ConsentService consentService;

    @Test
    void grantConsent_insertsNewGrantedRecordWithGenesisHash() {
        ConsentGrantRequest request = new ConsentGrantRequest("user-123", ConsentPurpose.MARKETING, "v1.0");
        when(consentRecordRepository.findTopByUserIdOrderByCreatedAtDescIdDesc("user-123"))
                .thenReturn(Optional.empty());
        when(consentRecordRepository.save(any(ConsentRecord.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        ConsentResponse response = consentService.grantConsent(request);

        ArgumentCaptor<ConsentRecord> captor = ArgumentCaptor.forClass(ConsentRecord.class);
        verify(consentRecordRepository).save(captor.capture());
        verify(consentRecordRepository, never()).delete(any());

        ConsentRecord saved = captor.getValue();
        assertThat(saved.getUserId()).isEqualTo("user-123");
        assertThat(saved.getPurpose()).isEqualTo(ConsentPurpose.MARKETING);
        assertThat(saved.getStatus()).isEqualTo(ConsentStatus.GRANTED);
        assertThat(saved.getPolicyVersion()).isEqualTo("v1.0");
        assertThat(saved.getPreviousHash()).isEqualTo(ConsentService.GENESIS_HASH);
        assertThat(saved.getAuditHash()).hasSize(64);

        assertThat(response.previousHash()).isEqualTo(ConsentService.GENESIS_HASH);
        assertThat(response.auditHash()).isEqualTo(saved.getAuditHash());
    }

    @Test
    void withdrawConsent_chainsOntoPreviousAuditHash() {
        Instant t1 = Instant.parse("2026-11-29T08:00:00Z");
        String firstHash = ConsentService.calculateAuditHash(
                "user-123", ConsentPurpose.ANALYTICS, ConsentStatus.GRANTED, "v1.0", t1, ConsentService.GENESIS_HASH
        );
        ConsentRecord prior = new ConsentRecord(
                "user-123", ConsentPurpose.ANALYTICS, ConsentStatus.GRANTED, "v1.0", t1, ConsentService.GENESIS_HASH, firstHash
        );

        when(consentRecordRepository.findTopByUserIdOrderByCreatedAtDescIdDesc("user-123"))
                .thenReturn(Optional.of(prior));
        when(consentRecordRepository.save(any(ConsentRecord.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        ConsentWithdrawRequest request = new ConsentWithdrawRequest("user-123", ConsentPurpose.ANALYTICS, "v1.1");
        ConsentResponse response = consentService.withdrawConsent(request);

        ArgumentCaptor<ConsentRecord> captor = ArgumentCaptor.forClass(ConsentRecord.class);
        verify(consentRecordRepository).save(captor.capture());
        verify(consentRecordRepository, never()).delete(any());

        ConsentRecord saved = captor.getValue();
        assertThat(saved.getStatus()).isEqualTo(ConsentStatus.WITHDRAWN);
        assertThat(saved.getPreviousHash()).isEqualTo(firstHash);
        assertThat(saved.getAuditHash()).isNotEqualTo(firstHash).hasSize(64);
        assertThat(response.previousHash()).isEqualTo(firstHash);
    }

    @Test
    void multipleConsentEvents_maintainValidHashChain() {
        when(consentRecordRepository.save(any(ConsentRecord.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        when(consentRecordRepository.findTopByUserIdOrderByCreatedAtDescIdDesc("USER001"))
                .thenReturn(Optional.empty());
        ConsentResponse first = consentService.grantConsent(
                new ConsentGrantRequest("USER001", ConsentPurpose.MARKETING, "v1.0")
        );

        ConsentRecord firstEntity = new ConsentRecord(
                first.userId(), first.purpose(), first.status(), first.policyVersion(),
                first.createdAt(), first.previousHash(), first.auditHash()
        );
        when(consentRecordRepository.findTopByUserIdOrderByCreatedAtDescIdDesc("USER001"))
                .thenReturn(Optional.of(firstEntity));
        ConsentResponse second = consentService.withdrawConsent(
                new ConsentWithdrawRequest("USER001", ConsentPurpose.MARKETING, "v1.0")
        );

        ConsentRecord secondEntity = new ConsentRecord(
                second.userId(), second.purpose(), second.status(), second.policyVersion(),
                second.createdAt(), second.previousHash(), second.auditHash()
        );
        when(consentRecordRepository.findTopByUserIdOrderByCreatedAtDescIdDesc("USER001"))
                .thenReturn(Optional.of(secondEntity));
        ConsentResponse third = consentService.grantConsent(
                new ConsentGrantRequest("USER001", ConsentPurpose.ANALYTICS, "v2.0")
        );

        ConsentRecord thirdEntity = new ConsentRecord(
                third.userId(), third.purpose(), third.status(), third.policyVersion(),
                third.createdAt(), third.previousHash(), third.auditHash()
        );

        assertThat(first.previousHash()).isEqualTo(ConsentService.GENESIS_HASH);
        assertThat(second.previousHash()).isEqualTo(first.auditHash());
        assertThat(third.previousHash()).isEqualTo(second.auditHash());

        when(consentRecordRepository.findByUserIdOrderByCreatedAtAscIdAsc("USER001"))
                .thenReturn(List.of(firstEntity, secondEntity, thirdEntity));

        ConsentAuditVerificationResponse verification = consentService.verifyConsentAuditTrail("USER001");
        assertThat(verification.valid()).isTrue();
        assertThat(verification.totalRecords()).isEqualTo(3);
        assertThat(verification.brokenRecordId()).isNull();
    }

    @Test
    void verifyConsentAuditTrail_whenRecordDataModified_returnsInvalid() {
        Instant t1 = Instant.parse("2026-11-29T08:00:00Z");
        String validHash = ConsentService.calculateAuditHash(
                "USER001", ConsentPurpose.MARKETING, ConsentStatus.GRANTED, "v1.0", t1, ConsentService.GENESIS_HASH
        );
        // Simulate tampered policyVersion ("v9.9" instead of "v1.0") with original auditHash
        ConsentRecord tampered = new ConsentRecord(
                "USER001", ConsentPurpose.MARKETING, ConsentStatus.GRANTED, "v9.9", t1, ConsentService.GENESIS_HASH, validHash
        );
        when(consentRecordRepository.findByUserIdOrderByCreatedAtAscIdAsc("USER001"))
                .thenReturn(List.of(tampered));

        ConsentAuditVerificationResponse verification = consentService.verifyConsentAuditTrail("USER001");

        assertThat(verification.valid()).isFalse();
        assertThat(verification.message()).contains("Tamper detected");
    }

    @Test
    void verifyConsentAuditTrail_whenPreviousHashIncorrect_returnsInvalid() {
        Instant t1 = Instant.parse("2026-11-29T08:00:00Z");
        Instant t2 = Instant.parse("2026-11-29T08:05:00Z");
        String h1 = ConsentService.calculateAuditHash(
                "USER001", ConsentPurpose.MARKETING, ConsentStatus.GRANTED, "v1.0", t1, ConsentService.GENESIS_HASH
        );
        String wrongPrevHash = "f".repeat(64);
        String h2 = ConsentService.calculateAuditHash(
                "USER001", ConsentPurpose.MARKETING, ConsentStatus.WITHDRAWN, "v1.0", t2, wrongPrevHash
        );

        ConsentRecord first = new ConsentRecord(
                "USER001", ConsentPurpose.MARKETING, ConsentStatus.GRANTED, "v1.0", t1, ConsentService.GENESIS_HASH, h1
        );
        ConsentRecord secondBroken = new ConsentRecord(
                "USER001", ConsentPurpose.MARKETING, ConsentStatus.WITHDRAWN, "v1.0", t2, wrongPrevHash, h2
        );
        when(consentRecordRepository.findByUserIdOrderByCreatedAtAscIdAsc("USER001"))
                .thenReturn(List.of(first, secondBroken));

        ConsentAuditVerificationResponse verification = consentService.verifyConsentAuditTrail("USER001");

        assertThat(verification.valid()).isFalse();
        assertThat(verification.message()).contains("Broken hash chain");
    }

    @Test
    void getConsentHistory_returnsAppendOnlyHistoryInOrder() {
        Instant t1 = Instant.parse("2026-11-29T08:00:00Z");
        Instant t2 = Instant.parse("2026-11-29T08:05:00Z");
        String h1 = ConsentService.calculateAuditHash(
                "user-123", ConsentPurpose.MARKETING, ConsentStatus.GRANTED, "v1.0", t1, ConsentService.GENESIS_HASH
        );
        String h2 = ConsentService.calculateAuditHash(
                "user-123", ConsentPurpose.MARKETING, ConsentStatus.WITHDRAWN, "v1.0", t2, h1
        );
        ConsentRecord granted = new ConsentRecord(
                "user-123", ConsentPurpose.MARKETING, ConsentStatus.GRANTED, "v1.0", t1, ConsentService.GENESIS_HASH, h1
        );
        ConsentRecord withdrawn = new ConsentRecord(
                "user-123", ConsentPurpose.MARKETING, ConsentStatus.WITHDRAWN, "v1.0", t2, h1, h2
        );
        when(consentRecordRepository.findByUserIdOrderByCreatedAtAscIdAsc("user-123"))
                .thenReturn(List.of(granted, withdrawn));

        List<ConsentResponse> history = consentService.getConsentHistory("user-123");

        assertThat(history).hasSize(2);
        assertThat(history.get(0).status()).isEqualTo(ConsentStatus.GRANTED);
        assertThat(history.get(1).status()).isEqualTo(ConsentStatus.WITHDRAWN);
    }

    @Test
    void checkConsent_whenLatestIsGranted_returnsTrue() {
        Instant t1 = Instant.parse("2026-11-29T08:00:00Z");
        ConsentRecord latest = new ConsentRecord(
                "USER001", ConsentPurpose.MARKETING, ConsentStatus.GRANTED, "v1.0", t1, ConsentService.GENESIS_HASH, "a".repeat(64)
        );
        when(consentRecordRepository.findTopByUserIdAndPurposeOrderByCreatedAtDescIdDesc("USER001", ConsentPurpose.MARKETING))
                .thenReturn(Optional.of(latest));

        ConsentCheckResponse response = consentService.checkConsent("USER001", ConsentPurpose.MARKETING);

        assertThat(response.userId()).isEqualTo("USER001");
        assertThat(response.purpose()).isEqualTo(ConsentPurpose.MARKETING);
        assertThat(response.hasConsent()).isTrue();
    }

    @Test
    void checkConsent_whenLatestIsWithdrawn_returnsFalse() {
        Instant t1 = Instant.parse("2026-11-29T08:00:00Z");
        ConsentRecord latest = new ConsentRecord(
                "USER001", ConsentPurpose.MARKETING, ConsentStatus.WITHDRAWN, "v1.0", t1, ConsentService.GENESIS_HASH, "b".repeat(64)
        );
        when(consentRecordRepository.findTopByUserIdAndPurposeOrderByCreatedAtDescIdDesc("USER001", ConsentPurpose.MARKETING))
                .thenReturn(Optional.of(latest));

        ConsentCheckResponse response = consentService.checkConsent("USER001", ConsentPurpose.MARKETING);

        assertThat(response.hasConsent()).isFalse();
    }

    @Test
    void checkConsent_whenNoRecordExists_returnsFalse() {
        when(consentRecordRepository.findTopByUserIdAndPurposeOrderByCreatedAtDescIdDesc("USER001", ConsentPurpose.ANALYTICS))
                .thenReturn(Optional.empty());

        ConsentCheckResponse response = consentService.checkConsent("USER001", ConsentPurpose.ANALYTICS);

        assertThat(response.hasConsent()).isFalse();
    }

    @Test
    void checkConsent_whenOlderGrantedFollowedByNewerWithdrawn_returnsFalse() {
        Instant t2 = Instant.parse("2026-11-29T08:05:00Z");
        ConsentRecord newerWithdrawn = new ConsentRecord(
                "USER001", ConsentPurpose.MARKETING, ConsentStatus.WITHDRAWN, "v1.1", t2, "a".repeat(64), "b".repeat(64)
        );
        when(consentRecordRepository.findTopByUserIdAndPurposeOrderByCreatedAtDescIdDesc("USER001", ConsentPurpose.MARKETING))
                .thenReturn(Optional.of(newerWithdrawn));

        ConsentCheckResponse response = consentService.checkConsent("USER001", ConsentPurpose.MARKETING);

        assertThat(response.hasConsent()).isFalse();
    }

    @Test
    void backfillLegacyAuditHashes_backfillsNullHashesChronologicallyAndPassesVerification() {
        Instant t1 = Instant.parse("2026-11-29T08:00:00Z");
        Instant t2 = Instant.parse("2026-11-29T08:05:00Z");

        ConsentRecord legacy1 = new ConsentRecord(
                "USER001", ConsentPurpose.MARKETING, ConsentStatus.GRANTED, "v1.0", t1, null, null
        );
        ReflectionTestUtils.setField(legacy1, "id", 4L);

        ConsentRecord legacy2 = new ConsentRecord(
                "USER001", ConsentPurpose.MARKETING, ConsentStatus.WITHDRAWN, "v1.0", t2, null, null
        );
        ReflectionTestUtils.setField(legacy2, "id", 5L);

        String expectedHash1 = ConsentService.calculateAuditHash(
                "USER001", ConsentPurpose.MARKETING, ConsentStatus.GRANTED, "v1.0", t1, ConsentService.GENESIS_HASH
        );
        String expectedHash2 = ConsentService.calculateAuditHash(
                "USER001", ConsentPurpose.MARKETING, ConsentStatus.WITHDRAWN, "v1.0", t2, expectedHash1
        );

        when(consentRecordRepository.findDistinctUserIdsWithMissingAuditHashes())
                .thenReturn(List.of("USER001"));
        when(consentRecordRepository.findByUserIdForUpdate("USER001"))
                .thenReturn(List.of(legacy1, legacy2));
        when(consentRecordRepository.backfillAuditHashes(4L, ConsentService.GENESIS_HASH, expectedHash1))
                .thenReturn(1);
        when(consentRecordRepository.backfillAuditHashes(5L, expectedHash1, expectedHash2))
                .thenReturn(1);

        int updated = consentService.backfillLegacyAuditHashes();

        assertThat(updated).isEqualTo(2);
        verify(consentRecordRepository).backfillAuditHashes(4L, ConsentService.GENESIS_HASH, expectedHash1);
        verify(consentRecordRepository).backfillAuditHashes(5L, expectedHash1, expectedHash2);

        ConsentRecord migrated1 = new ConsentRecord(
                "USER001", ConsentPurpose.MARKETING, ConsentStatus.GRANTED, "v1.0", t1, ConsentService.GENESIS_HASH, expectedHash1
        );
        ReflectionTestUtils.setField(migrated1, "id", 4L);
        ConsentRecord migrated2 = new ConsentRecord(
                "USER001", ConsentPurpose.MARKETING, ConsentStatus.WITHDRAWN, "v1.0", t2, expectedHash1, expectedHash2
        );
        ReflectionTestUtils.setField(migrated2, "id", 5L);

        when(consentRecordRepository.findByUserIdOrderByCreatedAtAscIdAsc("USER001"))
                .thenReturn(List.of(migrated1, migrated2));

        ConsentAuditVerificationResponse verification = consentService.verifyConsentAuditTrail("USER001");
        assertThat(verification.valid()).isTrue();
        assertThat(verification.totalRecords()).isEqualTo(2);
    }

    @Test
    void backfillLegacyAuditHashes_isIdempotentWhenRunAgain() {
        when(consentRecordRepository.findDistinctUserIdsWithMissingAuditHashes())
                .thenReturn(List.of());

        int updated = consentService.backfillLegacyAuditHashes();

        assertThat(updated).isZero();
        verify(consentRecordRepository, never()).findByUserIdForUpdate(anyString());
        verify(consentRecordRepository, never()).backfillAuditHashes(anyLong(), anyString(), anyString());
    }

    @Test
    void backfillLegacyAuditHashes_backfillsEmptyStringHashesForRecordId4() {
        Instant t1 = Instant.parse("2026-11-29T08:00:00Z");

        // Legacy record id 4: hashes are empty strings (''), not NULL -> was skipped by IS NULL checks
        ConsentRecord legacy4 = new ConsentRecord(
                "USER001", ConsentPurpose.MARKETING, ConsentStatus.GRANTED, "v1.0", t1, "", ""
        );
        ReflectionTestUtils.setField(legacy4, "id", 4L);

        String expectedHash1 = ConsentService.calculateAuditHash(
                "USER001", ConsentPurpose.MARKETING, ConsentStatus.GRANTED, "v1.0", t1, ConsentService.GENESIS_HASH
        );

        when(consentRecordRepository.findDistinctUserIdsWithMissingAuditHashes())
                .thenReturn(List.of("USER001"));
        when(consentRecordRepository.findByUserIdForUpdate("USER001"))
                .thenReturn(List.of(legacy4));
        when(consentRecordRepository.backfillAuditHashes(4L, ConsentService.GENESIS_HASH, expectedHash1))
                .thenReturn(1);

        int updated = consentService.backfillLegacyAuditHashes();

        assertThat(updated).isEqualTo(1);
        verify(consentRecordRepository).backfillAuditHashes(4L, ConsentService.GENESIS_HASH, expectedHash1);

        ConsentRecord migrated = new ConsentRecord(
                "USER001", ConsentPurpose.MARKETING, ConsentStatus.GRANTED, "v1.0", t1,
                ConsentService.GENESIS_HASH, expectedHash1
        );
        ReflectionTestUtils.setField(migrated, "id", 4L);

        when(consentRecordRepository.findByUserIdOrderByCreatedAtAscIdAsc("USER001"))
                .thenReturn(List.of(migrated));

        ConsentAuditVerificationResponse verification = consentService.verifyConsentAuditTrail("USER001");
        assertThat(verification.valid()).isTrue();
        assertThat(verification.totalRecords()).isEqualTo(1);
        assertThat(verification.brokenRecordId()).isNull();
    }

    @Test
    void backfillLegacyAuditHashes_doesNotRepairAlreadyHashedTamperedRecord() {
        Instant t1 = Instant.parse("2026-11-29T08:00:00Z");
        Instant t2 = Instant.parse("2026-11-29T08:05:00Z");
        String originalHash1 = ConsentService.calculateAuditHash(
                "USER001", ConsentPurpose.MARKETING, ConsentStatus.GRANTED, "v1.0", t1, ConsentService.GENESIS_HASH
        );
        // Record 4 has tampered policyVersion "v9.9" but already has hashes -> must NOT be repaired
        ConsentRecord tamperedExisting = new ConsentRecord(
                "USER001", ConsentPurpose.MARKETING, ConsentStatus.GRANTED, "v9.9", t1, ConsentService.GENESIS_HASH, originalHash1
        );
        ReflectionTestUtils.setField(tamperedExisting, "id", 4L);

        ConsentRecord legacySecond = new ConsentRecord(
                "USER001", ConsentPurpose.ANALYTICS, ConsentStatus.GRANTED, "v1.0", t2, null, null
        );
        ReflectionTestUtils.setField(legacySecond, "id", 5L);

        when(consentRecordRepository.findDistinctUserIdsWithMissingAuditHashes())
                .thenReturn(List.of("USER001"));
        when(consentRecordRepository.findByUserIdForUpdate("USER001"))
                .thenReturn(List.of(tamperedExisting, legacySecond));
        when(consentRecordRepository.backfillAuditHashes(eq(5L), eq(originalHash1), anyString()))
                .thenReturn(1);

        int updated = consentService.backfillLegacyAuditHashes();

        assertThat(updated).isEqualTo(1);
        verify(consentRecordRepository, never()).backfillAuditHashes(eq(4L), anyString(), anyString());
        verify(consentRecordRepository, times(1)).backfillAuditHashes(eq(5L), eq(originalHash1), anyString());

        when(consentRecordRepository.findByUserIdOrderByCreatedAtAscIdAsc("USER001"))
                .thenReturn(List.of(tamperedExisting));
        ConsentAuditVerificationResponse verification = consentService.verifyConsentAuditTrail("USER001");
        assertThat(verification.valid()).isFalse();
        assertThat(verification.brokenRecordId()).isEqualTo(4L);
    }
}
