package com.satiiish.smartpdf.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record VerifySubscriptionRequest(
        @NotBlank @Size(max = 128) String installationId,
        @NotBlank @Size(max = 128) String packageName,
        @NotBlank @Size(max = 128) String productId,
        @NotBlank @Size(max = 512) String purchaseToken
) {}
