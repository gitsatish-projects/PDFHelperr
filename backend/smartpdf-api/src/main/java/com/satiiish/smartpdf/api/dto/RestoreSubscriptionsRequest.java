package com.satiiish.smartpdf.api.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

public record RestoreSubscriptionsRequest(
        @NotBlank @Size(max = 128) String installationId,
        @NotBlank @Size(max = 128) String packageName,
        @NotEmpty @Valid List<PurchaseItem> purchases
) {
    public record PurchaseItem(
            @NotBlank @Size(max = 128) String productId,
            @NotBlank @Size(max = 512) String purchaseToken
    ) {}
}
