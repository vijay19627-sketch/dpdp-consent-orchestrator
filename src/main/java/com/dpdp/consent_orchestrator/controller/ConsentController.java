package com.dpdp.consent_orchestrator.controller;

import com.dpdp.consent_orchestrator.dto.ConsentAuditVerificationResponse;
import com.dpdp.consent_orchestrator.dto.ConsentCheckResponse;
import com.dpdp.consent_orchestrator.dto.ConsentGrantRequest;
import com.dpdp.consent_orchestrator.dto.ConsentResponse;
import com.dpdp.consent_orchestrator.dto.ConsentWithdrawRequest;
import com.dpdp.consent_orchestrator.enums.ConsentPurpose;
import com.dpdp.consent_orchestrator.service.ConsentService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class ConsentController {

    private final ConsentService consentService;

    public ConsentController(ConsentService consentService) {
        this.consentService = consentService;
    }

    @PostMapping("/consents/grant")
    public ResponseEntity<ConsentResponse> grantConsent(@Valid @RequestBody ConsentGrantRequest request) {
        ConsentResponse response = consentService.grantConsent(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/consents/withdraw")
    public ResponseEntity<ConsentResponse> withdrawConsent(@Valid @RequestBody ConsentWithdrawRequest request) {
        ConsentResponse response = consentService.withdrawConsent(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/consents/{userId}/history")
    public ResponseEntity<List<ConsentResponse>> getConsentHistory(@PathVariable String userId) {
        List<ConsentResponse> history = consentService.getConsentHistory(userId);
        return ResponseEntity.ok(history);
    }

    @GetMapping("/consent/check")
    public ResponseEntity<ConsentCheckResponse> checkConsent(
            @RequestParam @NotBlank String userId,
            @RequestParam ConsentPurpose purpose
    ) {
        ConsentCheckResponse response = consentService.checkConsent(userId, purpose);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/consents/{userId}/audit/verify")
    public ResponseEntity<ConsentAuditVerificationResponse> verifyAuditTrail(@PathVariable String userId) {
        ConsentAuditVerificationResponse response = consentService.verifyConsentAuditTrail(userId);
        return ResponseEntity.ok(response);
    }
}
