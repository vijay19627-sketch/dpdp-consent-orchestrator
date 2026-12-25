package com.dpdp.consent_orchestrator.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.dpdp.consent_orchestrator.dto.ErasureRequestResponse;
import com.dpdp.consent_orchestrator.entity.ErasureRequest;
import com.dpdp.consent_orchestrator.enums.ErasureStatus;
import com.dpdp.consent_orchestrator.repository.ErasureRequestRepository;
import com.dpdp.consent_orchestrator.repository.UserPersonalDataRepository;
import com.dpdp.consent_orchestrator.service.ErasureRejectionService;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class ErasureServiceTest {

    @Mock
    private ErasureRequestRepository erasureRequestRepository;

    @Mock
    private UserPersonalDataRepository userPersonalDataRepository;

    @Mock
    private ErasureRejectionService erasureRejectionService;

    @InjectMocks
    private ErasureService erasureService;

    @Test
    void submitErasureRequest_createsPendingRequest() {
        String userId = "USER001";
        String reason = "GDPR erasure";

        when(erasureRequestRepository.findByUserIdForUpdate(userId))
                .thenReturn(List.of());
        when(erasureRequestRepository.save(any(ErasureRequest.class)))
                .thenAnswer(invocation -> {
                    ErasureRequest r = invocation.getArgument(0);
                    r.setId(1L);
                    return r;
                });

        ErasureRequestResponse response = erasureService.submitErasureRequest(userId, reason);

        assertThat(response.id()).isEqualTo(1L);
        assertThat(response.userId()).isEqualTo(userId);
        assertThat(response.status()).isEqualTo(ErasureStatus.PENDING);
        assertThat(response.reason()).isEqualTo(reason);
        assertThat(response.requestedAt()).isNotNull();
        assertThat(response.processedAt()).isNull();
        verify(erasureRequestRepository).save(any(ErasureRequest.class));
    }

    @Test
    void submitErasureRequest_duplicateWhilePending_returnsExistingNoNewSave() {
        String userId = "USER001";
        ErasureRequest existing = new ErasureRequest(userId, ErasureStatus.PENDING, "first reason", Instant.now());
        ReflectionTestUtils.setField(existing, "id", 1L);

        when(erasureRequestRepository.findByUserIdForUpdate(userId))
                .thenReturn(List.of(existing));

        ErasureRequestResponse response = erasureService.submitErasureRequest(userId, "another reason");

        assertThat(response.id()).isEqualTo(1L);
        assertThat(response.status()).isEqualTo(ErasureStatus.PENDING);
        assertThat(response.reason()).isEqualTo("first reason");
        verify(erasureRequestRepository, never()).save(any());
    }

    @Test
    void submitErasureRequest_afterCompleted_allowsNewPending() {
        String userId = "USER001";
        ErasureRequest completed = new ErasureRequest(userId, ErasureStatus.COMPLETED, "old reason", Instant.now());
        ReflectionTestUtils.setField(completed, "id", 1L);

        when(erasureRequestRepository.findByUserIdForUpdate(userId))
                .thenReturn(List.of(completed));
        when(erasureRequestRepository.save(any(ErasureRequest.class)))
                .thenAnswer(invocation -> {
                    ErasureRequest r = invocation.getArgument(0);
                    r.setId(2L);
                    return r;
                });

        ErasureRequestResponse response = erasureService.submitErasureRequest(userId, "new reason");

        assertThat(response.id()).isEqualTo(2L);
        assertThat(response.status()).isEqualTo(ErasureStatus.PENDING);
        assertThat(response.reason()).isEqualTo("new reason");
        verify(erasureRequestRepository).save(any(ErasureRequest.class));
    }

    @Test
    void submitErasureRequest_concurrentDuplicate_noPreviousRequest_returnsExisting() {
        String userId = "USER001";
        String reason = "GDPR erasure";
        Instant now = Instant.parse("2026-11-30T10:00:00Z");

        ErasureRequest existingPending = new ErasureRequest(userId, ErasureStatus.PENDING, "concurrent reason", now);
        ReflectionTestUtils.setField(existingPending, "id", 7L);

        when(erasureRequestRepository.findByUserIdForUpdate(userId))
                .thenReturn(List.of())
                .thenReturn(List.of(existingPending));
        doThrow(new DataIntegrityViolationException("Duplicate active_user_id"))
                .when(erasureRequestRepository).save(any(ErasureRequest.class));

        ErasureRequestResponse response = erasureService.submitErasureRequest(userId, reason);

        assertThat(response.id()).isEqualTo(7L);
        assertThat(response.userId()).isEqualTo(userId);
        assertThat(response.status()).isEqualTo(ErasureStatus.PENDING);
        assertThat(response.reason()).isEqualTo("concurrent reason");
        verify(erasureRequestRepository, times(1)).save(any(ErasureRequest.class));
        verify(erasureRequestRepository, times(2)).findByUserIdForUpdate(userId);
    }

    @Test
    void processErasureRequest_happyPath_completesAndDeletesPersonalData() {
        String userId = "USER001";
        Instant now = Instant.parse("2026-11-30T10:00:00Z");
        ErasureRequest request = new ErasureRequest(userId, ErasureStatus.PENDING, "reason", now);
        ReflectionTestUtils.setField(request, "id", 1L);

        when(erasureRequestRepository.claimRequest(1L, ErasureStatus.IN_PROGRESS, ErasureStatus.PENDING))
                .thenReturn(1);
        when(erasureRequestRepository.findById(1L))
                .thenReturn(Optional.of(request));

        erasureService.processErasureRequest(1L);

        verify(erasureRequestRepository).claimRequest(1L, ErasureStatus.IN_PROGRESS, ErasureStatus.PENDING);
        verify(userPersonalDataRepository).deleteByUserId(userId);
        assertThat(request.getStatus()).isEqualTo(ErasureStatus.COMPLETED);
        assertThat(request.getProcessedAt()).isNotNull();
        verify(erasureRequestRepository).save(request);
    }

    @Test
    void processErasureRequest_whenNoPersonalData_stillCompletes() {
        String userId = "USER002";
        Instant now = Instant.parse("2026-11-30T10:00:00Z");
        ErasureRequest request = new ErasureRequest(userId, ErasureStatus.PENDING, "reason", now);
        ReflectionTestUtils.setField(request, "id", 2L);

        when(erasureRequestRepository.claimRequest(2L, ErasureStatus.IN_PROGRESS, ErasureStatus.PENDING))
                .thenReturn(1);
        when(erasureRequestRepository.findById(2L))
                .thenReturn(Optional.of(request));

        erasureService.processErasureRequest(2L);

        verify(userPersonalDataRepository).deleteByUserId(userId);
        assertThat(request.getStatus()).isEqualTo(ErasureStatus.COMPLETED);
        assertThat(request.getProcessedAt()).isNotNull();
    }

    @Test
    void processErasureRequest_alreadyClaimedByAnotherWorker_returnsEarly() {
        when(erasureRequestRepository.claimRequest(1L, ErasureStatus.IN_PROGRESS, ErasureStatus.PENDING))
                .thenReturn(0);

        erasureService.processErasureRequest(1L);

        verify(erasureRequestRepository, never()).findById(anyLong());
        verify(userPersonalDataRepository, never()).deleteByUserId(anyString());
        verify(erasureRequestRepository, never()).save(any());
    }

    @Test
    void processErasureRequest_deleteFails_callsSeparateRejectionService() {
        String userId = "USER001";
        Instant now = Instant.parse("2026-11-30T10:00:00Z");
        ErasureRequest request = new ErasureRequest(userId, ErasureStatus.PENDING, "reason", now);
        ReflectionTestUtils.setField(request, "id", 1L);

        when(erasureRequestRepository.claimRequest(1L, ErasureStatus.IN_PROGRESS, ErasureStatus.PENDING))
                .thenReturn(1);
        when(erasureRequestRepository.findById(1L))
                .thenReturn(Optional.of(request));
        doThrow(new RuntimeException("Database down"))
                .when(userPersonalDataRepository).deleteByUserId(userId);

        assertThatThrownBy(() -> erasureService.processErasureRequest(1L))
                .isInstanceOf(ErasureService.ErasureProcessingException.class);

        // Rejection is delegated to a separate bean (no self-invocation),
        // so PROPAGATION_REQUIRES_NEW is honoured at runtime.
        verify(erasureRejectionService).markRejected(1L);
    }

    @Test
    void processErasureRequest_neverTouchesConsentRecords() {
        String userId = "USER001";
        Instant now = Instant.parse("2026-11-30T10:00:00Z");
        ErasureRequest request = new ErasureRequest(userId, ErasureStatus.PENDING, "reason", now);
        ReflectionTestUtils.setField(request, "id", 1L);

        when(erasureRequestRepository.claimRequest(1L, ErasureStatus.IN_PROGRESS, ErasureStatus.PENDING))
                .thenReturn(1);
        when(erasureRequestRepository.findById(1L))
                .thenReturn(Optional.of(request));

        erasureService.processErasureRequest(1L);

        verify(userPersonalDataRepository).deleteByUserId(userId);
        assertThat(request.getStatus()).isEqualTo(ErasureStatus.COMPLETED);
        // No ConsentRecord repository interaction is possible (not injected)
    }

    @Test
    void processPendingErasureRequests_whenPendingRequestExists_callsProcessErasureRequest() {
        ErasureRequest pending = new ErasureRequest("USER001", ErasureStatus.PENDING, "reason", Instant.now());
        ReflectionTestUtils.setField(pending, "id", 1L);

        when(erasureRequestRepository.findTop1ByStatusOrderByRequestedAtAsc(ErasureStatus.PENDING))
                .thenReturn(Optional.of(pending));
        when(erasureRequestRepository.claimRequest(1L, ErasureStatus.IN_PROGRESS, ErasureStatus.PENDING))
                .thenReturn(1);
        when(erasureRequestRepository.findById(1L))
                .thenReturn(Optional.of(pending));

        erasureService.processPendingErasureRequests();

        verify(erasureRequestRepository).findTop1ByStatusOrderByRequestedAtAsc(ErasureStatus.PENDING);
        verify(erasureRequestRepository).claimRequest(1L, ErasureStatus.IN_PROGRESS, ErasureStatus.PENDING);
        verify(erasureRejectionService, never()).markRejected(anyLong());
    }

    @Test
    void processPendingErasureRequests_whenNoPendingRequest_doesNotCallProcessErasureRequest() {
        when(erasureRequestRepository.findTop1ByStatusOrderByRequestedAtAsc(ErasureStatus.PENDING))
                .thenReturn(Optional.empty());

        erasureService.processPendingErasureRequests();

        verify(erasureRequestRepository).findTop1ByStatusOrderByRequestedAtAsc(ErasureStatus.PENDING);
        verify(erasureRequestRepository, never()).claimRequest(anyLong(), any(), any());
        verify(erasureRejectionService, never()).markRejected(anyLong());
    }

    @Test
    void processPendingErasureRequests_whenProcessingFails_logsErrorAndContinues() {
        ErasureRequest pending = new ErasureRequest("USER001", ErasureStatus.PENDING, "reason", Instant.now());
        ReflectionTestUtils.setField(pending, "id", 1L);

        when(erasureRequestRepository.findTop1ByStatusOrderByRequestedAtAsc(ErasureStatus.PENDING))
                .thenReturn(Optional.of(pending));
        when(erasureRequestRepository.claimRequest(1L, ErasureStatus.IN_PROGRESS, ErasureStatus.PENDING))
                .thenReturn(1);
        when(erasureRequestRepository.findById(1L))
                .thenReturn(Optional.of(pending));
        doThrow(new RuntimeException("Processing failed"))
                .when(userPersonalDataRepository).deleteByUserId("USER001");

        // Should not throw - the scheduled worker catches and logs exceptions
        assertThatCode(() -> erasureService.processPendingErasureRequests())
                .doesNotThrowAnyException();

        verify(erasureRejectionService).markRejected(1L);
    }
}
