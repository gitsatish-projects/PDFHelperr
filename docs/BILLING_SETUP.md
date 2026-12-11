# Google Play Billing Setup

## Subscription Identifiers
- **Product ID:** `pdfhelperr_premium_monthly`
- **Base Plan ID:** `monthly-auto-renewing`
- **Type:** Auto-renewing monthly subscription (Play Billing Library `8.0.0`)

## Verification & Security Flow
1. `PlayBillingManager` queries `ProductDetails` for `pdfhelperr_premium_monthly` / `monthly-auto-renewing` and launches `BillingClient.launchBillingFlow`.
2. Pending purchases display a clear waiting message (`BillingFlowState.PendingPurchase`) without unlocking premium prematurely.
3. On `PurchaseState.PURCHASED`, the app sends `{ installationId, packageName, productId, purchaseToken }` to `POST /api/v1/subscriptions/verify` signed with HMAC-SHA256 headers.
4. `smartpdf-api` verifies the token directly against the Google Play Developer API (`purchases().subscriptionsv2().get(...)`), acknowledges if pending, stores the authoritative state in PostgreSQL, and returns `EntitlementResponse`.
5. `EntitlementEvaluator` enforces bounded offline caching (revalidation recommended at 24h; revoked after 7 days stale or past `expiryTimeMillis`).
6. **Restore Purchases:** Calls `BillingClient.queryPurchasesAsync` and posts active tokens to `POST /api/v1/subscriptions/restore`, re-linking the Google Play subscription to the current `installationId` without requiring login.
7. **RTDN:** `POST /api/v1/google/rtdn` decodes Google Play Pub/Sub notifications and always performs a fresh `subscriptionsv2.get` lookup before updating PostgreSQL.
