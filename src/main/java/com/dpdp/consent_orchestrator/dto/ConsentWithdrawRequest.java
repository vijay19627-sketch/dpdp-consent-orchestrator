package com.dpdp.consent_orchestrator.dto;

import com.dpdp.consent_orchestrator.enums.ConsentPurpose;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record ConsentWithdrawRequest(
        @NotBlank(message = "userId is required")
        String userId,

        @NotNull(message = "purpose is required")
        ConsentPurpose purpose,

        @NotBlank(message = "policyVersion is required")
        String policyVersion
) {
}
