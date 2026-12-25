package com.dpdp.consent_orchestrator.dto;

public record ConsentAuditVerificationResponse(
        String userId,
        boolean valid,
        int totalRecords,
        Long brokenRecordId,
        String message
) {
}
