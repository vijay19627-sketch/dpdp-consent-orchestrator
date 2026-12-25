package com.dpdp.consent_orchestrator.dto;

import com.dpdp.consent_orchestrator.entity.ConsentRecord;
import com.dpdp.consent_orchestrator.enums.ConsentPurpose;
import com.dpdp.consent_orchestrator.enums.ConsentStatus;
import java.time.Instant;

public record ConsentResponse(
        Long id,
        String userId,
        ConsentPurpose purpose,
        ConsentStatus status,
        String policyVersion,
        Instant createdAt,
        String previousHash,
        String auditHash
) {
    public static ConsentResponse from(ConsentRecord record) {
        return new ConsentResponse(
                record.getId(),
                record.getUserId(),
                record.getPurpose(),
                record.getStatus(),
                record.getPolicyVersion(),
                record.getCreatedAt(),
                record.getPreviousHash(),
                record.getAuditHash()
        );
    }
}
