package com.dpdp.consent_orchestrator.service;

import com.dpdp.consent_orchestrator.dto.ErasureRequestResponse;
import com.dpdp.consent_orchestrator.entity.ErasureRequest;
import com.dpdp.consent_orchestrator.entity.UserPersonalData;
import com.dpdp.consent_orchestrator.enums.ErasureStatus;
import com.dpdp.consent_orchestrator.repository.ErasureRequestRepository;
import com.dpdp.consent_orchestrator.repository.UserPersonalDataRepository;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ErasureService {

    private static final Logger log = LoggerFactory.getLogger(ErasureService.class);

    private final ErasureRequestRepository erasureRequestRepository;
    private final UserPersonalDataRepository userPersonalDataRepository;
    private final ErasureRejectionService erasureRejectionService;

    public ErasureService(
            ErasureRequestRepository erasureRequestRepository,
            UserPersonalDataRepository userPersonalDataRepository,
            ErasureRejectionService erasureRejectionService
    ) {
        this.erasureRequestRepository = erasureRequestRepository;
        this.userPersonalDataRepository = userPersonalDataRepository;
        this.erasureRejectionService = erasureRejectionService;
    }

    /**
     * Submits a new erasure request for the given user.
     * <p>
     * Concurrency-safe: existing requests for the user are locked with a
     * pessimistic write lock ({@code SELECT ... FOR UPDATE}) inside the
     * transaction, and a database-level unique constraint on
     * {@code active_user_id} (a generated column that equals {@code user_id}
     * only for {@code PENDING} / {@code IN_PROGRESS} rows) guarantees that a
     * user can never have more than one active erasure request, even when no
     * previous request exists. Historical {@code COMPLETED} and {@code REJECTED}
     * requests produce a {@code NULL} active_user_id and are not constrained.
     *
     * @param userId the user whose personal data is to be erased
     * @param reason the reason for the erasure request
     * @return the created (or existing non-terminal) erasure request
     */
    @Transactional
    public ErasureRequestResponse submitErasureRequest(String userId, String reason) {
        List<ErasureRequest> existing = erasureRequestRepository.findByUserIdForUpdate(userId);

        ErasureRequest nonTerminal = existing.stream()
                .filter(r -> r.getStatus() == ErasureStatus.PENDING || r.getStatus() == ErasureStatus.IN_PROGRESS)
                .findFirst()
                .orElse(null);

        if (nonTerminal != null) {
            return toResponse(nonTerminal);
        }

        ErasureRequest request = new ErasureRequest(
                userId,
                ErasureStatus.PENDING,
                reason,
                Instant.now()
        );
        try {
            ErasureRequest saved = erasureRequestRepository.save(request);
            return toResponse(saved);
        } catch (DataIntegrityViolationException ex) {
            // Unique constraint on active_user_id violated: a concurrent
            // submission created a PENDING / IN_PROGRESS request for this
            // user between the lock query and the insert. Re-query and return
            // the existing non-terminal request instead of duplicating it.
            List<ErasureRequest> retry = erasureRequestRepository.findByUserIdForUpdate(userId);
            ErasureRequest existingAfterConflict = retry.stream()
                    .filter(r -> r.getStatus() == ErasureStatus.PENDING || r.getStatus() == ErasureStatus.IN_PROGRESS)
                    .findFirst()
                    .orElse(null);
            if (existingAfterConflict != null) {
                return toResponse(existingAfterConflict);
            }
            throw new ErasureSubmissionException(
                    "Failed to submit erasure request for user " + userId, ex
            );
        }
    }

    /**
     * Processes a single erasure request.
     * <p>
     * Flow: {@code PENDING -> IN_PROGRESS -> COMPLETED}.
     * <ul>
     *   <li>Atomically claims the request by flipping {@code PENDING} to
     *       {@code IN_PROGRESS} only when the current status is still
     *       {@code PENDING} (affected-rows == 1 means this worker owns it).</li>
     *   <li>Deletes the {@link UserPersonalData} row for the user.</li>
     *   <li>Marks the request {@code COMPLETED} with {@code processedAt}.</li>
     *   <li>{@link ConsentRecord} rows and the SHA-256 audit chain are never
     *       touched.</li>
     * </ul>
     * <p>
     * If processing fails, the processing transaction is rolled back (undoing
     * the {@code IN_PROGRESS} claim and the personal-data delete), and the
     * request is marked {@code REJECTED} in a separate {@code REQUIRES_NEW}
     * transaction so the rejection is not lost with the rollback.
     *
     * @param requestId the id of the erasure request to process
     */
    @Transactional
    public void processErasureRequest(Long requestId) {
        int claimed = erasureRequestRepository.claimRequest(
                requestId,
                ErasureStatus.IN_PROGRESS,
                ErasureStatus.PENDING
        );

        if (claimed == 0) {
            // Already claimed or completed by another worker; nothing to do.
            return;
        }

        ErasureRequest request = erasureRequestRepository.findById(requestId)
                .orElseThrow(() -> new IllegalStateException("Claimed erasure request not found: " + requestId));

        try {
            userPersonalDataRepository.deleteByUserId(request.getUserId());

            request.setStatus(ErasureStatus.COMPLETED);
            request.setProcessedAt(Instant.now());
            erasureRequestRepository.save(request);
        } catch (Exception ex) {
            // The current transaction rolls back here (IN_PROGRESS claim + delete undone).
            // Mark REJECTED via a separate bean so PROPAGATION_REQUIRES_NEW is honoured
            // and the rejection persists independently of the rolled-back transaction.
            erasureRejectionService.markRejected(requestId);
            throw new ErasureProcessingException("Erasure processing failed for request " + requestId, ex);
        }
    }

    @Transactional(readOnly = true)
    public List<ErasureRequestResponse> listByUserId(String userId) {
        return erasureRequestRepository.findByUserIdForUpdate(userId).stream()
                .map(this::toResponse)
                .toList();
    }

    /**
     * Scheduled background worker that automatically processes pending erasure
     * requests. Runs with a fixed delay between invocations so overlapping
     * executions cannot occur within a single scheduler thread.
     * <p>
     * Each request is claimed atomically via {@link #processErasureRequest(Long)}
     * (PENDING -> IN_PROGRESS only when still PENDING), so even if multiple
     * scheduler threads exist, the same request cannot be processed twice.
     */
    @Scheduled(fixedDelayString = "${app.erasure.scheduler.fixed-delay-ms:30000}")
    @Transactional
    public void processPendingErasureRequests() {
        erasureRequestRepository.findTop1ByStatusOrderByRequestedAtAsc(ErasureStatus.PENDING)
                .ifPresent(request -> {
                    try {
                        processErasureRequest(request.getId());
                    } catch (Exception ex) {
                        log.error("Erasure processing failed for request {}", request.getId(), ex);
                    }
                });
    }

    @Transactional(readOnly = true)
    public ErasureRequestResponse getById(Long requestId) {
        ErasureRequest request = erasureRequestRepository.findById(requestId)
                .orElseThrow(() -> new IllegalStateException("Erasure request not found: " + requestId));
        return toResponse(request);
    }

    private ErasureRequestResponse toResponse(ErasureRequest request) {
        return new ErasureRequestResponse(
                request.getId(),
                request.getUserId(),
                request.getStatus(),
                request.getReason(),
                request.getRequestedAt(),
                request.getProcessedAt()
        );
    }

    public static class ErasureProcessingException extends RuntimeException {
        public ErasureProcessingException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    public static class ErasureSubmissionException extends RuntimeException {
        public ErasureSubmissionException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
