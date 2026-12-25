package com.dpdp.consent_orchestrator.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.dpdp.consent_orchestrator.dto.ConsentAuditVerificationResponse;
import com.dpdp.consent_orchestrator.dto.ConsentCheckResponse;
import com.dpdp.consent_orchestrator.dto.ConsentGrantRequest;
import com.dpdp.consent_orchestrator.dto.ConsentResponse;
import com.dpdp.consent_orchestrator.dto.ConsentWithdrawRequest;
import com.dpdp.consent_orchestrator.enums.ConsentPurpose;
import com.dpdp.consent_orchestrator.enums.ConsentStatus;
import com.dpdp.consent_orchestrator.service.ConsentService;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

class ConsentControllerTest {

    private static final String GENESIS = "0".repeat(64);
    private static final String HASH_1 = "a".repeat(64);
    private static final String HASH_2 = "b".repeat(64);

    private ConsentService consentService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        consentService = mock(ConsentService.class);
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mockMvc = MockMvcBuilders.standaloneSetup(new ConsentController(consentService))
                .setValidator(validator)
                .build();
    }

    @Test
    void grantConsent_returnsCreatedResponse() throws Exception {
        ConsentResponse response = new ConsentResponse(
                1L, "user-123", ConsentPurpose.MARKETING, ConsentStatus.GRANTED, "v1.0",
                Instant.parse("2026-11-29T08:00:00Z"), GENESIS, HASH_1
        );
        when(consentService.grantConsent(any(ConsentGrantRequest.class))).thenReturn(response);

        mockMvc.perform(post("/api/v1/consents/grant")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "userId": "user-123",
                                  "purpose": "MARKETING",
                                  "policyVersion": "v1.0"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.userId").value("user-123"))
                .andExpect(jsonPath("$.purpose").value("MARKETING"))
                .andExpect(jsonPath("$.status").value("GRANTED"))
                .andExpect(jsonPath("$.policyVersion").value("v1.0"))
                .andExpect(jsonPath("$.previousHash").value(GENESIS))
                .andExpect(jsonPath("$.auditHash").value(HASH_1));
    }

    @Test
    void withdrawConsent_returnsCreatedResponse() throws Exception {
        ConsentResponse response = new ConsentResponse(
                2L, "user-123", ConsentPurpose.ANALYTICS, ConsentStatus.WITHDRAWN, "v1.1",
                Instant.parse("2026-11-29T08:05:00Z"), HASH_1, HASH_2
        );
        when(consentService.withdrawConsent(any(ConsentWithdrawRequest.class))).thenReturn(response);

        mockMvc.perform(post("/api/v1/consents/withdraw")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "userId": "user-123",
                                  "purpose": "ANALYTICS",
                                  "policyVersion": "v1.1"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(2))
                .andExpect(jsonPath("$.purpose").value("ANALYTICS"))
                .andExpect(jsonPath("$.status").value("WITHDRAWN"))
                .andExpect(jsonPath("$.policyVersion").value("v1.1"));
    }

    @Test
    void grantConsent_withInvalidPayload_returnsBadRequest() throws Exception {
        mockMvc.perform(post("/api/v1/consents/grant")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "userId": "",
                                  "purpose": null,
                                  "policyVersion": ""
                                }
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void getConsentHistory_returnsOkWithHistoryList() throws Exception {
        List<ConsentResponse> history = List.of(
                new ConsentResponse(1L, "user-123", ConsentPurpose.MARKETING, ConsentStatus.GRANTED, "v1.0",
                        Instant.parse("2026-11-29T08:00:00Z"), GENESIS, HASH_1),
                new ConsentResponse(2L, "user-123", ConsentPurpose.MARKETING, ConsentStatus.WITHDRAWN, "v1.0",
                        Instant.parse("2026-11-29T08:05:00Z"), HASH_1, HASH_2)
        );
        when(consentService.getConsentHistory("user-123")).thenReturn(history);

        mockMvc.perform(get("/api/v1/consents/user-123/history"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].status").value("GRANTED"))
                .andExpect(jsonPath("$[1].status").value("WITHDRAWN"));
    }

    @Test
    void checkConsent_returnsOkWithHasConsent() throws Exception {
        when(consentService.checkConsent("USER001", ConsentPurpose.MARKETING))
                .thenReturn(new ConsentCheckResponse("USER001", ConsentPurpose.MARKETING, true));

        mockMvc.perform(get("/api/v1/consent/check")
                        .param("userId", "USER001")
                        .param("purpose", "MARKETING"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value("USER001"))
                .andExpect(jsonPath("$.purpose").value("MARKETING"))
                .andExpect(jsonPath("$.hasConsent").value(true));
    }

    @Test
    void verifyAuditTrail_returnsOkWithVerificationResult() throws Exception {
        when(consentService.verifyConsentAuditTrail("USER001"))
                .thenReturn(new ConsentAuditVerificationResponse("USER001", true, 2, null, "Audit hash chain verified"));

        mockMvc.perform(get("/api/v1/consents/USER001/audit/verify"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value("USER001"))
                .andExpect(jsonPath("$.valid").value(true))
                .andExpect(jsonPath("$.totalRecords").value(2));
    }
}
