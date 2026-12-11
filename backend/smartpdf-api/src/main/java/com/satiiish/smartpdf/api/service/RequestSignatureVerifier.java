package com.satiiish.smartpdf.api.service;

import com.satiiish.smartpdf.api.config.AppProperties;
import com.satiiish.smartpdf.api.exception.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;

@Service
public class RequestSignatureVerifier {

    private final AppProperties properties;

    public RequestSignatureVerifier(AppProperties properties) {
        this.properties = properties;
    }

    public void verifyClientRequest(
            String installationId,
            String timestampHeader,
            String nonceHeader,
            String signatureHeader,
            String method,
            String path
    ) {
        AppProperties.Security sec = properties.security();
        if (sec == null || !sec.enforceRequestSignature()) {
            return;
        }
        if (installationId == null || installationId.isBlank()
                || timestampHeader == null || timestampHeader.isBlank()
                || nonceHeader == null || nonceHeader.isBlank()
                || signatureHeader == null || signatureHeader.isBlank()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "MISSING_SIGNATURE", "Signed request headers are required");
        }
        long timestampSeconds;
        try {
            timestampSeconds = Long.parseLong(timestampHeader);
        } catch (NumberFormatException ex) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_TIMESTAMP", "Invalid X-App-Timestamp header");
        }
        long nowSeconds = Instant.now().getEpochSecond();
        if (Math.abs(nowSeconds - timestampSeconds) > sec.signatureMaxSkewSeconds()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "EXPIRED_SIGNATURE", "Request signature timestamp expired");
        }
        String canonical = method + "\n" + path + "\n" + installationId + "\n" + timestampHeader + "\n" + nonceHeader;
        String expected = hmacSha256Hex(sec.clientHmacSecret(), canonical);
        if (!MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                signatureHeader.toLowerCase().getBytes(StandardCharsets.UTF_8)
        )) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_SIGNATURE", "Request signature mismatch");
        }
    }

    public void verifyRtdnToken(String tokenParam, String authHeader) {
        AppProperties.Security sec = properties.security();
        if (sec == null || sec.rtdnVerificationToken() == null || sec.rtdnVerificationToken().isBlank()) {
            return;
        }
        String expected = sec.rtdnVerificationToken();
        boolean tokenMatches = tokenParam != null && MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                tokenParam.getBytes(StandardCharsets.UTF_8)
        );
        boolean bearerMatches = authHeader != null && authHeader.startsWith("Bearer ") && MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                authHeader.substring("Bearer ".length()).getBytes(StandardCharsets.UTF_8)
        );
        if (!tokenMatches && !bearerMatches) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_RTDN_TOKEN", "Invalid Pub/Sub verification token");
        }
    }

    public static String hmacSha256Hex(String secret, String payload) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] raw = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(raw);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to compute HMAC-SHA256", e);
        }
    }
}
