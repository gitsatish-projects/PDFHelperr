package com.satiiish.smartpdf.api.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record PubSubPushRequest(
        Message message,
        String subscription
) {
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Message(
            String data,
            String messageId,
            String publishTime
    ) {}
}
