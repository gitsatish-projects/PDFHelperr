package com.satiiish.smartpdf.api.controller;

import com.satiiish.smartpdf.api.dto.EntitlementResponse;
import com.satiiish.smartpdf.api.service.EntitlementService;
import com.satiiish.smartpdf.api.service.RequestSignatureVerifier;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/entitlements")
@Validated
public class EntitlementController {

    private final EntitlementService entitlementService;
    private final RequestSignatureVerifier signatureVerifier;

    public EntitlementController(
            EntitlementService entitlementService,
            RequestSignatureVerifier signatureVerifier
    ) {
        this.entitlementService = entitlementService;
        this.signatureVerifier = signatureVerifier;
    }

    @GetMapping
    public ResponseEntity<EntitlementResponse> getEntitlements(
            @RequestParam @NotBlank String installationId,
            @RequestHeader(value = "X-App-Timestamp", required = false) String timestamp,
            @RequestHeader(value = "X-App-Nonce", required = false) String nonce,
            @RequestHeader(value = "X-App-Signature", required = false) String signature
    ) {
        signatureVerifier.verifyClientRequest(
                installationId,
                timestamp,
                nonce,
                signature,
                "GET",
                "/api/v1/entitlements"
        );
        return ResponseEntity.ok(entitlementService.getEntitlements(installationId));
    }
}
