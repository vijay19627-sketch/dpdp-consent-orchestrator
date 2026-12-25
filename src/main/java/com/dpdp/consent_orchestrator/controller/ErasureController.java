package com.dpdp.consent_orchestrator.controller;

import com.dpdp.consent_orchestrator.dto.ErasureRequestResponse;
import com.dpdp.consent_orchestrator.service.ErasureService;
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
@RequestMapping("/api/v1/erasures")
public class ErasureController {

    private final ErasureService erasureService;

    public ErasureController(ErasureService erasureService) {
        this.erasureService = erasureService;
    }

    /**
     * Submits an erasure request for the given user.
     * <p>
     * Authentication: HTTP Basic (same as the rest of the API). No role-based
     * authorization is implemented, so any authenticated user may submit or
     * query erasure requests for any userId in this demo.
     *
     * @param request the erasure submission payload
     * @return the created (or existing non-terminal) erasure request
     */
    @PostMapping("/requests")
    public ResponseEntity<ErasureRequestResponse> submitErasureRequest(@Valid @RequestBody ErasureSubmissionRequest request) {
        ErasureRequestResponse response = erasureService.submitErasureRequest(request.userId(), request.reason());
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    /**
     * Lists erasure requests for a user.
     *
     * @param userId the user whose requests to list
     * @return list of erasure requests
     */
    @GetMapping("/requests")
    public ResponseEntity<List<ErasureRequestResponse>> listByUserId(
            @RequestParam @NotBlank String userId
    ) {
        List<ErasureRequestResponse> responses = erasureService.listByUserId(userId);
        return ResponseEntity.ok(responses);
    }

    /**
     * Gets a single erasure request by id.
     *
     * @param id the erasure request id
     * @return the erasure request
     */
    @GetMapping("/requests/{id}")
    public ResponseEntity<ErasureRequestResponse> getById(@PathVariable Long id) {
        ErasureRequestResponse response = erasureService.getById(id);
        return ResponseEntity.ok(response);
    }

    public record ErasureSubmissionRequest(
            @NotBlank(message = "userId is required") String userId,
            String reason
    ) {
    }
}
