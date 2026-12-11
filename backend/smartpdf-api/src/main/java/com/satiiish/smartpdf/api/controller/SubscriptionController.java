package com.satiiish.smartpdf.api.controller;

import com.satiiish.smartpdf.api.dto.EntitlementResponse;
import com.satiiish.smartpdf.api.dto.RestoreSubscriptionsRequest;
import com.satiiish.smartpdf.api.dto.VerifySubscriptionRequest;
import com.satiiish.smartpdf.api.service.EntitlementService;
import com.satiiish.smartpdf.api.service.RequestSignatureVerifier;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/subscriptions")
public class SubscriptionController {

    private final EntitlementService entitlementService;
    private final RequestSignatureVerifier signatureVerifier;

    public SubscriptionController(
            EntitlementService entitlementService,
            RequestSignatureVerifier signatureVerifier
    ) {
        this.entitlementService = entitlementService;
        this.signatureVerifier = signatureVerifier;
    }

    @PostMapping("/verify")
    public ResponseEntity<EntitlementResponse> verify(
            @RequestHeader(value = "X-App-Timestamp", required = false) String timestamp,
            @RequestHeader(value = "X-App-Nonce", required = false) String nonce,
            @RequestHeader(value = "X-App-Signature", required = false) String signature,
            @Valid @RequestBody VerifySubscriptionRequest request
    ) {
        signatureVerifier.verifyClientRequest(
                request.installationId(),
                timestamp,
                nonce,
                signature,
                "POST",
                "/api/v1/subscriptions/verify"
        );
        return ResponseEntity.ok(entitlementService.verifyAndGrant(request));
    }

    @PostMapping("/restore")
    public ResponseEntity<EntitlementResponse> restore(
            @RequestHeader(value = "X-App-Timestamp", required = false) String timestamp,
            @RequestHeader(value = "X-App-Nonce", required = false) String nonce,
            @RequestHeader(value = "X-App-Signature", required = false) String signature,
            @Valid @RequestBody RestoreSubscriptionsRequest request
    ) {
        signatureVerifier.verifyClientRequest(
                request.installationId(),
                timestamp,
                nonce,
                signature,
                "POST",
                "/api/v1/subscriptions/restore"
        );
        return ResponseEntity.ok(entitlementService.restorePurchases(request));
    }
}
