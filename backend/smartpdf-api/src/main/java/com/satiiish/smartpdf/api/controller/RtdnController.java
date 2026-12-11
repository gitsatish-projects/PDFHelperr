package com.satiiish.smartpdf.api.controller;

import com.satiiish.smartpdf.api.dto.PubSubPushRequest;
import com.satiiish.smartpdf.api.service.RequestSignatureVerifier;
import com.satiiish.smartpdf.api.service.RtdnProcessingService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/google/rtdn")
public class RtdnController {

    private final RtdnProcessingService rtdnProcessingService;
    private final RequestSignatureVerifier signatureVerifier;

    public RtdnController(
            RtdnProcessingService rtdnProcessingService,
            RequestSignatureVerifier signatureVerifier
    ) {
        this.rtdnProcessingService = rtdnProcessingService;
        this.signatureVerifier = signatureVerifier;
    }

    @PostMapping
    public ResponseEntity<Void> receiveNotification(
            @RequestParam(value = "token", required = false) String token,
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody PubSubPushRequest request
    ) {
        signatureVerifier.verifyRtdnToken(token, authorization);
        rtdnProcessingService.processPubSubPush(request);
        return ResponseEntity.noContent().build();
    }
}
