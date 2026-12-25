package com.dpdp.consent_orchestrator.config;

import com.dpdp.consent_orchestrator.service.ConsentService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
public class LegacyConsentAuditBackfillRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(LegacyConsentAuditBackfillRunner.class);

    private final ConsentService consentService;

    public LegacyConsentAuditBackfillRunner(ConsentService consentService) {
        this.consentService = consentService;
    }

    @Override
    public void run(ApplicationArguments args) {
        int updated = consentService.backfillLegacyAuditHashes();
        if (updated > 0) {
            log.info("Backfilled SHA-256 audit hashes for {} legacy consent record(s)", updated);
        }
    }
}
