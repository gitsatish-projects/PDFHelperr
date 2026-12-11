# AdMob & UMP Consent Setup

## Development Mode
Debug builds automatically use Google's official test AdMob App ID and test ad unit IDs (`ADS_CONFIGURED = true` in `app/build.gradle.kts`):
- App ID: `ca-app-pub-3940256099942544~3347511713`
- Banner: `ca-app-pub-3940256099942544/6300978111`
- Interstitial: `ca-app-pub-3940256099942544/1033173712`
- Rewarded: `ca-app-pub-3940256099942544/5224354917`

## Production Guardrail
In `release` builds, `ADS_CONFIGURED` defaults to `false` until **all** of the following environment/Gradle properties are provided:
- `ADMOB_PROD_APP_ID`
- `ADMOB_PROD_BANNER_ID`
- `ADMOB_PROD_INTERSTITIAL_ID`
- `ADMOB_PROD_REWARDED_ID`

## Placement & Privacy Rules Enforced in Code
- **Premium Users:** `AdController.initializeIfAllowed` and `BannerAdSlot` strictly short-circuit when `isPremium == true`.
- **Zero Disruption:** No ads appear inside `PdfViewerScreen`, `PdfEditorScreen`, `ScannerScreen`, `OcrScreen`, or `PdfSecurityScreen`. Interstitials only trigger after completed merge/split/compress/scan exports and respect a server-configurable cooldown (`interstitialCooldownSeconds`, default `180s`).
- **UMP Consent:** `ConsentManager.gatherConsent` runs on launch for non-premium users and exposes privacy options in Settings when required.
