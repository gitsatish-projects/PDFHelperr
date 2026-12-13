# Google Play Publishing Guide — PDFHelperr

## 1. Play Console App Setup
1. Create app **PDFHelperr** (`com.satiiish.smartpdf`), default language English, category Productivity.
2. Upload artwork from `docs/playstore/`:
   - App Icon (512x512 PNG)
   - Feature Graphic (1024x500 PNG)
   - Phone screenshots (capture from emulator/device)
3. Copy Store Listing text from `docs/playstore/STORE_LISTING.md`.
4. Publish `docs/site/` to GitHub Pages (`https://gitsatish-projects.github.io/PDFHelperr/`) via the included `.github/workflows/pages.yml` workflow and enter the Privacy Policy URL in Play Console.
5. Complete **Data Safety** and **Content Rating** using `docs/playstore/DATA_SAFETY_AND_RATING.md`.

## 2. Subscription Product Configuration
1. **Monetize &rarr; Products &rarr; Subscriptions &rarr; Create subscription**:
   - Product ID: `pdfhelperr_premium_monthly`
2. Add Base Plan:
   - Base Plan ID: `monthly-auto-renewing`
   - Type: Auto-renewing, 1 Month billing period, configure regional pricing.
3. Activate base plan before testing billing.

## 3. Link Google Cloud Service Account & RTDN
1. In Google Cloud Console, enable **Google Play Android Developer API** and **Cloud Pub/Sub API**.
2. Create a Service Account, download its JSON key (store outside Git!), and grant **Financial data & Order management** permissions in Play Console (**Users and permissions**).
3. Create a Pub/Sub topic for RTDN, grant publish rights to `google-play-developer-notifications@system.gserviceaccount.com`, and configure a push subscription pointing to:
   `https://<your-api-domain>/api/v1/google/rtdn?token=<GOOGLE_RTDN_VERIFICATION_TOKEN>`.
4. Enter the Pub/Sub topic path in Play Console **Monetization setup**.

## 4. Internal Testing & Production Rollout
1. Generate a signed release `.aab` (`.\gradlew.bat :app:bundleRelease`) using your release upload keystore.
2. Upload to **Internal testing** track first, add license testers, and verify purchase + restore + RTDN end-to-end.
3. Promote to Production only after explicit sign-off.
