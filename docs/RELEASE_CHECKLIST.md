# Release Checklist — PDFHelperr (v1.0.0)

## Automated Engineering Readiness
- [x] Multi-module Android project (`compileSdk = 36`, `targetSdk = 36`, `minSdk = 26`, Java/Kotlin 17)
- [x] Hybrid Apache 2.0 PDF engine (`PdfRenderer` + `PdfBox-Android`) with structural validation
- [x] All MVP tools implemented with zero placeholder buttons
- [x] Spring Boot 3.4.5 + PostgreSQL Flyway migrations + Docker Compose + integration tests
- [x] GitHub Actions CI/CD workflow
- [x] Store listing copy, Data Safety answers, static Privacy Policy & Support HTML pages, Play Store PNG icon & feature graphic

## Remaining Manual / Account-Authorized Actions Before Production
1. **GitHub & Website Hosting:** Push repo to GitHub (`satiiish/PDFHelperr`) and enable GitHub Pages on `docs/site/` (or Cloudflare Pages) so Privacy Policy & Support URLs are live.
2. **Release Upload Keystore:** Generate `release.jks` (`keytool -genkey -v ...`), store securely outside Git, and configure `keystore.properties` (or GitHub Actions secrets) to sign `app-release.aab`.
3. **Google Cloud & Play Console:**
   - Enable Google Play Android Developer API + Cloud Pub/Sub; create Service Account JSON key.
   - Create app `com.satiiish.smartpdf` in Play Console, configure subscription `pdfhelperr_premium_monthly` (`monthly-auto-renewing`), and link RTDN Pub/Sub push URL.
4. **Google AdMob:** Register `PDFHelperr` in AdMob, create Banner/Interstitial/Rewarded unit IDs, and pass `ADMOB_PROD_*` properties to release builds.
5. **Backend Deployment:** Deploy `backend/smartpdf-api` + PostgreSQL with HTTPS and production environment variables.
6. **Internal Testing & Production Approval:** Upload signed `app-release.aab` to Play Console Internal Testing, capture real device screenshots for Play Store, verify billing/RTDN with a license tester, and approve final production rollout.
