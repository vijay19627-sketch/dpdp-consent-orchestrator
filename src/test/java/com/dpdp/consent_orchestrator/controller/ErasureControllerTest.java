package com.dpdp.consent_orchestrator.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.dpdp.consent_orchestrator.dto.ErasureRequestResponse;
import com.dpdp.consent_orchestrator.enums.ErasureStatus;
import com.dpdp.consent_orchestrator.service.ErasureService;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

class ErasureControllerTest {

    private ErasureService erasureService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        erasureService = mock(ErasureService.class);
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mockMvc = MockMvcBuilders.standaloneSetup(new ErasureController(erasureService))
                .setValidator(validator)
                .build();
    }

    @Test
    void submitErasureRequest_returnsCreated() throws Exception {
        ErasureRequestResponse response = new ErasureRequestResponse(
                1L, "USER001", ErasureStatus.PENDING, "GDPR erasure",
                Instant.parse("2026-11-30T10:00:00Z"), null
        );
        when(erasureService.submitErasureRequest(anyString(), anyString())).thenReturn(response);

        mockMvc.perform(post("/api/v1/erasures/requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "userId": "USER001",
                                  "reason": "GDPR erasure"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.userId").value("USER001"))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.reason").value("GDPR erasure"));
    }

    @Test
    void submitErasureRequest_withInvalidPayload_returnsBadRequest() throws Exception {
        mockMvc.perform(post("/api/v1/erasures/requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "userId": "",
                                  "reason": "test"
                                }
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void listByUserId_returnsOkWithRequestList() throws Exception {
        List<ErasureRequestResponse> responses = List.of(
                new ErasureRequestResponse(
                        1L, "USER001", ErasureStatus.PENDING, "reason",
                        Instant.parse("2026-11-30T10:00:00Z"), null
                ),
                new ErasureRequestResponse(
                        2L, "USER001", ErasureStatus.COMPLETED, "reason",
                        Instant.parse("2026-11-29T10:00:00Z"),
                        Instant.parse("2026-11-30T11:00:00Z")
                )
        );
        when(erasureService.listByUserId("USER001")).thenReturn(responses);

        mockMvc.perform(get("/api/v1/erasures/requests")
                        .param("userId", "USER001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].status").value("PENDING"))
                .andExpect(jsonPath("$[1].status").value("COMPLETED"));
    }

    @Test
    void listByUserId_withMissingUserId_returnsBadRequest() throws Exception {
        mockMvc.perform(get("/api/v1/erasures/requests")
                        .param("userId", ""))
                .andExpect(status().isBadRequest());
    }

    @Test
    void getById_returnsOkWithRequest() throws Exception {
        ErasureRequestResponse response = new ErasureRequestResponse(
                1L, "USER001", ErasureStatus.COMPLETED, "reason",
                Instant.parse("2026-11-29T10:00:00Z"),
                Instant.parse("2026-11-30T11:00:00Z")
        );
        when(erasureService.getById(1L)).thenReturn(response);

        mockMvc.perform(get("/api/v1/erasures/requests/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.processedAt").isNotEmpty());
    }
}
