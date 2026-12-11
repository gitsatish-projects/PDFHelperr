package com.satiiish.smartpdf.api.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.satiiish.smartpdf.api.domain.RtdnEventEntity;
import com.satiiish.smartpdf.api.dto.DeveloperNotificationPayload;
import com.satiiish.smartpdf.api.dto.PubSubPushRequest;
import com.satiiish.smartpdf.api.exception.ApiException;
import com.satiiish.smartpdf.api.repository.RtdnEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;

@Service
public class RtdnProcessingService {

    private static final Logger log = LoggerFactory.getLogger(RtdnProcessingService.class);

    private final ObjectMapper objectMapper;
    private final RtdnEventRepository rtdnEventRepository;
    private final EntitlementService entitlementService;

    public RtdnProcessingService(
            ObjectMapper objectMapper,
            RtdnEventRepository rtdnEventRepository,
            EntitlementService entitlementService
    ) {
        this.objectMapper = objectMapper;
        this.rtdnEventRepository = rtdnEventRepository;
        this.entitlementService = entitlementService;
    }

    @Transactional
    public void processPubSubPush(PubSubPushRequest pushRequest) {
        if (pushRequest == null || pushRequest.message() == null
                || pushRequest.message().data() == null || pushRequest.message().messageId() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_RTDN_PAYLOAD", "Missing Pub/Sub message fields");
        }
        String messageId = pushRequest.message().messageId();
        if (rtdnEventRepository.findByPubsubMessageId(messageId).isPresent()) {
            log.info("Ignoring duplicate RTDN messageId={}", messageId);
            return;
        }

        DeveloperNotificationPayload payload = decodePayload(pushRequest.message().data());
        RtdnEventEntity event = new RtdnEventEntity();
        event.setPubsubMessageId(messageId);
        event.setPackageName(payload.packageName() != null ? payload.packageName() : "unknown");
        event.setEventTimeMillis(payload.eventTimeMillis());
        event.setReceivedAt(Instant.now());

        if (payload.testNotification() != null) {
            event.setProcessingStatus("TEST_NOTIFICATION_OK");
            event.setProcessedAt(Instant.now());
            rtdnEventRepository.save(event);
            log.info("Processed Google Play RTDN test notification messageId={}", messageId);
            return;
        }

        DeveloperNotificationPayload.SubscriptionNotification sub = payload.subscriptionNotification();
        if (sub == null || sub.purchaseToken() == null || sub.purchaseToken().isBlank()) {
            event.setProcessingStatus("IGNORED_NO_SUBSCRIPTION_TOKEN");
            event.setProcessedAt(Instant.now());
            rtdnEventRepository.save(event);
            return;
        }

        event.setNotificationType(sub.notificationType());
        event.setSubscriptionId(sub.subscriptionId());
        event.setPurchaseTokenHash(TokenHashUtil.sha256(sub.purchaseToken()));
        event.setProcessingStatus("RECEIVED");
        rtdnEventRepository.save(event);

        // Always perform a fresh lookup against Google Play Developer API; never trust notification state alone.
        try {
            entitlementService.refreshByPurchaseToken(
                    payload.packageName(),
                    sub.subscriptionId(),
                    sub.purchaseToken()
            );
            event.setProcessingStatus("VERIFIED_WITH_PLAY_API");
            event.setProcessedAt(Instant.now());
            rtdnEventRepository.save(event);
        } catch (RuntimeException ex) {
            event.setProcessingStatus("PLAY_API_LOOKUP_FAILED");
            event.setErrorMessage(ex.getMessage());
            event.setProcessedAt(Instant.now());
            rtdnEventRepository.save(event);
            throw ex;
        }
    }

    private DeveloperNotificationPayload decodePayload(String base64Data) {
        try {
            byte[] decoded = Base64.getDecoder().decode(base64Data);
            String json = new String(decoded, StandardCharsets.UTF_8);
            return objectMapper.readValue(json, DeveloperNotificationPayload.class);
        } catch (Exception e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_RTDN_DATA", "Unable to decode RTDN notification", e);
        }
    }
}
