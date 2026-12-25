package com.dpdp.consent_orchestrator.dto;

import com.dpdp.consent_orchestrator.enums.ErasureStatus;
import java.time.Instant;

public record ErasureRequestResponse(
        Long id,
        String userId,
        ErasureStatus status,
        String reason,
        Instant requestedAt,
        Instant processedAt
) {
}
