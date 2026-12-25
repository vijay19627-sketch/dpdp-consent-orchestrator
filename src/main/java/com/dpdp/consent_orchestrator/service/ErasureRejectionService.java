package com.dpdp.consent_orchestrator.service;

import com.dpdp.consent_orchestrator.entity.ErasureRequest;
import com.dpdp.consent_orchestrator.enums.ErasureStatus;
import com.dpdp.consent_orchestrator.repository.ErasureRequestRepository;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Separate Spring bean so that {@link #markRejected(Long)} runs through the
 * AOP proxy and {@code PROPAGATION_REQUIRES_NEW} is honoured.
 * <p>
 * Calling this from {@link ErasureService} (a different bean) avoids the
 * self-invocation problem that caused {@code REQUIRES_NEW} to be ignored when
 * {@code markRejected} lived on the same class instance.
 */
@Service
public class ErasureRejectionService {

    private final ErasureRequestRepository erasureRequestRepository;

    public ErasureRejectionService(ErasureRequestRepository erasureRequestRepository) {
        this.erasureRequestRepository = erasureRequestRepository;
    }

    /**
     * Marks an erasure request as {@code REJECTED} in its own transaction
     * ({@code PROPAGATION_REQUIRES_NEW}). Used after a processing failure so
     * the rejection persists independently of the rolled-back processing
     * transaction.
     *
     * @param requestId the id of the erasure request to reject
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markRejected(Long requestId) {
        ErasureRequest request = erasureRequestRepository.findById(requestId)
                .orElseThrow(() -> new IllegalStateException("Erasure request not found: " + requestId));

        request.setStatus(ErasureStatus.REJECTED);
        request.setProcessedAt(Instant.now());
        erasureRequestRepository.save(request);
    }
}
