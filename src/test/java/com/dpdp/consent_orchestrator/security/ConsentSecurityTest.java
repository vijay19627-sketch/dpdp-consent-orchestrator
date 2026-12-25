package com.dpdp.consent_orchestrator.security;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.dpdp.consent_orchestrator.config.SecurityConfig;
import com.dpdp.consent_orchestrator.controller.ConsentController;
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
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(ConsentController.class)
@Import(SecurityConfig.class)
@TestPropertySource(properties = {
        "spring.security.user.name=apiuser",
        "spring.security.user.password=test-secret"
})
class ConsentSecurityTest {

    private static final String GENESIS = "0".repeat(64);
    private static final String HASH_1 = "a".repeat(64);

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ConsentService consentService;

    @Test
    void grantConsent_withValidBasicAuth_returnsCreated() throws Exception {
        ConsentResponse response = new ConsentResponse(
                1L, "user-123", ConsentPurpose.MARKETING, ConsentStatus.GRANTED, "v1.0",
                Instant.now(), GENESIS, HASH_1
        );
        when(consentService.grantConsent(any(ConsentGrantRequest.class))).thenReturn(response);

        mockMvc.perform(post("/api/v1/consents/grant")
                        .with(httpBasic("apiuser", "test-secret"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "userId": "user-123",
                                  "purpose": "MARKETING",
                                  "policyVersion": "v1.0"
                                }
                                """))
                .andExpect(status().isCreated());
    }

    @Test
    void withdrawConsent_withValidBasicAuth_returnsCreated() throws Exception {
        ConsentResponse response = new ConsentResponse(
                2L, "user-123", ConsentPurpose.ANALYTICS, ConsentStatus.WITHDRAWN, "v1.0",
                Instant.now(), HASH_1, "b".repeat(64)
        );
        when(consentService.withdrawConsent(any(ConsentWithdrawRequest.class))).thenReturn(response);

        mockMvc.perform(post("/api/v1/consents/withdraw")
                        .with(httpBasic("apiuser", "test-secret"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "userId": "user-123",
                                  "purpose": "ANALYTICS",
                                  "policyVersion": "v1.0"
                                }
                                """))
                .andExpect(status().isCreated());
    }

    @Test
    void grantConsent_withInvalidBasicAuth_returnsUnauthorized() throws Exception {
        mockMvc.perform(post("/api/v1/consents/grant")
                        .with(httpBasic("apiuser", "wrong-secret"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "userId": "user-123",
                                  "purpose": "MARKETING",
                                  "policyVersion": "v1.0"
                                }
                                """))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void grantConsent_withoutAuth_returnsUnauthorized() throws Exception {
        mockMvc.perform(post("/api/v1/consents/grant")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "userId": "user-123",
                                  "purpose": "MARKETING",
                                  "policyVersion": "v1.0"
                                }
                                """))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void getHistory_withValidBasicAuth_returnsOk() throws Exception {
        when(consentService.getConsentHistory("user-123")).thenReturn(List.of());

        mockMvc.perform(get("/api/v1/consents/user-123/history")
                        .with(httpBasic("apiuser", "test-secret")))
                .andExpect(status().isOk());
    }

    @Test
    void checkConsent_withValidBasicAuth_returnsOk() throws Exception {
        when(consentService.checkConsent("USER001", ConsentPurpose.MARKETING))
                .thenReturn(new ConsentCheckResponse("USER001", ConsentPurpose.MARKETING, true));

        mockMvc.perform(get("/api/v1/consent/check")
                        .param("userId", "USER001")
                        .param("purpose", "MARKETING")
                        .with(httpBasic("apiuser", "test-secret")))
                .andExpect(status().isOk());
    }

    @Test
    void checkConsent_withoutAuth_returnsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/v1/consent/check")
                        .param("userId", "USER001")
                        .param("purpose", "MARKETING"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void verifyAuditTrail_withValidBasicAuth_returnsOk() throws Exception {
        when(consentService.verifyConsentAuditTrail("USER001"))
                .thenReturn(new ConsentAuditVerificationResponse("USER001", true, 1, null, "Audit hash chain verified"));

        mockMvc.perform(get("/api/v1/consents/USER001/audit/verify")
                        .with(httpBasic("apiuser", "test-secret")))
                .andExpect(status().isOk());
    }
}
