package com.dpdp.consent_orchestrator.dto;

import com.dpdp.consent_orchestrator.enums.ConsentPurpose;

public record ConsentCheckResponse(
        String userId,
        ConsentPurpose purpose,
        boolean hasConsent
) {
}
