package com.satiiish.smartpdf.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.satiiish.smartpdf.api.domain.EntitlementStatus;
import com.satiiish.smartpdf.api.dto.DeveloperNotificationPayload;
import com.satiiish.smartpdf.api.dto.PubSubPushRequest;
import com.satiiish.smartpdf.api.dto.RestoreSubscriptionsRequest;
import com.satiiish.smartpdf.api.dto.VerifySubscriptionRequest;
import com.satiiish.smartpdf.api.service.GooglePlayBillingGateway;
import com.satiiish.smartpdf.api.service.PlaySubscriptionVerificationResult;
import com.satiiish.smartpdf.api.service.RequestSignatureVerifier;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.List;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SmartPdfApiIntegrationTest {

    private static final String TEST_SECRET = "test-hmac-secret-key";
    private static final String PACKAGE_NAME = "com.satiiish.smartpdf";
    private static final String PRODUCT_ID = "pdfhelperr_premium_monthly";
    private static final String BASE_PLAN_ID = "monthly-auto-renewing";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private GooglePlayBillingGateway billingGateway;

    @Test
    void healthEndpointIsUp() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void configEndpointReturnsSeededProductAndSupportDetails() throws Exception {
        mockMvc.perform(get("/api/v1/config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.packageName").value(PACKAGE_NAME))
                .andExpect(jsonPath("$.subscriptionProductId").value(PRODUCT_ID))
                .andExpect(jsonPath("$.subscriptionBasePlanId").value(BASE_PLAN_ID))
                .andExpect(jsonPath("$.supportEmail").value("gitsatish@gmail.com"));
    }

    @Test
    void verifySubscriptionRejectsUnsignedRequest() throws Exception {
        VerifySubscriptionRequest req = new VerifySubscriptionRequest(
                "install-unsigned-1",
                PACKAGE_NAME,
                PRODUCT_ID,
                "token-unsigned-1"
        );
        mockMvc.perform(post("/api/v1/subscriptions/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("MISSING_SIGNATURE"));
    }

    @Test
    void verifySubscriptionAndFetchEntitlementsAndRtdnRefresh() throws Exception {
        String installationId = "install-123";
        String token = "play-token-abc";
        long futureExpiry = Instant.now().plusSeconds(3600 * 24 * 30).toEpochMilli();

        when(billingGateway.fetchAndAcknowledgeIfNeeded(PACKAGE_NAME, PRODUCT_ID, token))
                .thenReturn(new PlaySubscriptionVerificationResult(
                        PRODUCT_ID,
                        BASE_PLAN_ID,
                        "GPA.1234-5678",
                        EntitlementStatus.ACTIVE,
                        "ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED",
                        true,
                        Instant.now().toEpochMilli(),
                        futureExpiry
                ));

        String ts = String.valueOf(Instant.now().getEpochSecond());
        String nonce = "nonce-1";
        String sig = RequestSignatureVerifier.hmacSha256Hex(
                TEST_SECRET,
                "POST\n/api/v1/subscriptions/verify\n" + installationId + "\n" + ts + "\n" + nonce
        );

        VerifySubscriptionRequest req = new VerifySubscriptionRequest(
                installationId,
                PACKAGE_NAME,
                PRODUCT_ID,
                token
        );

        mockMvc.perform(post("/api/v1/subscriptions/verify")
                        .header("X-App-Timestamp", ts)
                        .header("X-App-Nonce", nonce)
                        .header("X-App-Signature", sig)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isPremium").value(true))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.productId").value(PRODUCT_ID));

        String getNonce = "nonce-2";
        String getSig = RequestSignatureVerifier.hmacSha256Hex(
                TEST_SECRET,
                "GET\n/api/v1/entitlements\n" + installationId + "\n" + ts + "\n" + getNonce
        );
        mockMvc.perform(get("/api/v1/entitlements")
                        .param("installationId", installationId)
                        .header("X-App-Timestamp", ts)
                        .header("X-App-Nonce", getNonce)
                        .header("X-App-Signature", getSig))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isPremium").value(true))
                .andExpect(jsonPath("$.autoRenewing").value(true));

        // Now simulate RTDN expiration notification -> must trigger a fresh Play API lookup!
        when(billingGateway.fetchAndAcknowledgeIfNeeded(PACKAGE_NAME, PRODUCT_ID, token))
                .thenReturn(new PlaySubscriptionVerificationResult(
                        PRODUCT_ID,
                        BASE_PLAN_ID,
                        "GPA.1234-5678",
                        EntitlementStatus.EXPIRED,
                        "ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED",
                        false,
                        Instant.now().minusSeconds(10000).toEpochMilli(),
                        Instant.now().minusSeconds(60).toEpochMilli()
                ));

        DeveloperNotificationPayload devNotif = new DeveloperNotificationPayload(
                "1.0",
                PACKAGE_NAME,
                Instant.now().toEpochMilli(),
                new DeveloperNotificationPayload.SubscriptionNotification("1.0", 13, token, PRODUCT_ID),
                null
        );
        String encoded = Base64.getEncoder().encodeToString(
                objectMapper.writeValueAsString(devNotif).getBytes(StandardCharsets.UTF_8)
        );
        PubSubPushRequest push = new PubSubPushRequest(
                new PubSubPushRequest.Message(encoded, "msg-rtdn-1", Instant.now().toString()),
                "projects/test/subscriptions/rtdn"
        );

        mockMvc.perform(post("/api/v1/google/rtdn")
                        .param("token", "test-rtdn-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(push)))
                .andExpect(status().isNoContent());

        // Duplicate RTDN messageId should be idempotent and not call billingGateway again
        mockMvc.perform(post("/api/v1/google/rtdn")
                        .param("token", "test-rtdn-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(push)))
                .andExpect(status().isNoContent());

        verify(billingGateway, times(2)).fetchAndAcknowledgeIfNeeded(PACKAGE_NAME, PRODUCT_ID, token);

        String getNonce2 = "nonce-3";
        String getSig2 = RequestSignatureVerifier.hmacSha256Hex(
                TEST_SECRET,
                "GET\n/api/v1/entitlements\n" + installationId + "\n" + ts + "\n" + getNonce2
        );
        mockMvc.perform(get("/api/v1/entitlements")
                        .param("installationId", installationId)
                        .header("X-App-Timestamp", ts)
                        .header("X-App-Nonce", getNonce2)
                        .header("X-App-Signature", getSig2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isPremium").value(false))
                .andExpect(jsonPath("$.status").value("EXPIRED"));
    }

    @Test
    void restorePurchasesAssociatesNewInstallationId() throws Exception {
        String newInstallId = "install-new-device-99";
        String token = "play-token-restore";
        long futureExpiry = Instant.now().plusSeconds(86400L * 15).toEpochMilli();

        when(billingGateway.fetchAndAcknowledgeIfNeeded(PACKAGE_NAME, PRODUCT_ID, token))
                .thenReturn(new PlaySubscriptionVerificationResult(
                        PRODUCT_ID,
                        BASE_PLAN_ID,
                        "GPA.RESTORE-1",
                        EntitlementStatus.ACTIVE,
                        "ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED",
                        true,
                        Instant.now().toEpochMilli(),
                        futureExpiry
                ));

        String ts = String.valueOf(Instant.now().getEpochSecond());
        String nonce = "nonce-restore";
        String sig = RequestSignatureVerifier.hmacSha256Hex(
                TEST_SECRET,
                "POST\n/api/v1/subscriptions/restore\n" + newInstallId + "\n" + ts + "\n" + nonce
        );

        RestoreSubscriptionsRequest req = new RestoreSubscriptionsRequest(
                newInstallId,
                PACKAGE_NAME,
                List.of(new RestoreSubscriptionsRequest.PurchaseItem(PRODUCT_ID, token))
        );

        mockMvc.perform(post("/api/v1/subscriptions/restore")
                        .header("X-App-Timestamp", ts)
                        .header("X-App-Nonce", nonce)
                        .header("X-App-Signature", sig)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.installationId").value(newInstallId))
                .andExpect(jsonPath("$.isPremium").value(true));
    }
}
