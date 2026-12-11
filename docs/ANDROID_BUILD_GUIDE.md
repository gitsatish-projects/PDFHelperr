# Android Build Guide

## Prerequisites
- **JDK 17** (`JAVA_HOME` pointing to JDK 17)
- **Android SDK 36** (`platforms;android-36`, `build-tools;36.0.0`, `platform-tools`)
- **Gradle 8.13** (included via `./gradlew` / `.\gradlew.bat`)

## Local Setup
1. Verify `local.properties` points to your Android SDK:
   ```properties
   sdk.dir=E\:\\Android\\Sdk
   ```
2. **Debug APK Build:**
   ```powershell
   $env:JAVA_HOME = "C:\Program Files\Java\jdk-17"
   .\gradlew.bat :app:assembleDebug
   ```
   Output: `app/build/outputs/apk/debug/app-debug.apk`
3. **Unit Tests Across All Modules:**
   ```powershell
   .\gradlew.bat testDebugUnitTest :domain:model:test :domain:entitlement:test :domain:usecase:test
   ```
4. **Release AAB Build (with signing & production config):**
   Create `keystore.properties` (git-ignored) at repo root:
   ```properties
   storeFile=path/to/release.jks
   storePassword=...
   keyAlias=...
   keyPassword=...
   ```
   Pass production endpoints/IDs via Gradle properties or environment variables:
   - `SMARTPDF_PROD_API_URL`
   - `SMARTPDF_PROD_HMAC_SECRET`
   - `ADMOB_PROD_APP_ID`, `ADMOB_PROD_BANNER_ID`, `ADMOB_PROD_INTERSTITIAL_ID`, `ADMOB_PROD_REWARDED_ID`
   Then run:
   ```powershell
   .\gradlew.bat :app:bundleRelease
   ```
   Output: `app/build/outputs/bundle/release/app-release.aab`
