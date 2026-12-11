# Testing Guide

## 1. Automated Test Suites
- **Domain Unit Tests:** `PdfPageRangeParserTest`, `EntitlementEvaluatorTest`, `PdfUseCasesTest`
- **Network Tests:** `SmartPdfApiServiceTest` (OkHttp `MockWebServer` verifying HMAC headers & JSON parsing)
- **Monetization Policy Tests:** `AdControllerPolicyTest` (verifies zero ads for Premium & unconfigured release builds)
- **PDF Engine Tests (Robolectric + Real PDF Fixtures via `PdfTestFixtures`):**
  - `PdfValidatorTest`: 1-page PDFs, 50-page mixed-size PDFs, encrypted PDFs (missing/wrong/valid password), empty 0-byte files, malformed PDFs
  - `PdfBoxManipulationEngineTest`: Merge preserving originals, range split, rotate/reorder/extract/delete, Image-to-PDF, and measurable JPEG image-stream compression
  - `PdfBoxSecurityEngineTest`: AES-256 encryption + password failure + unlock verification
  - `PdfBoxAnnotationEngineTest`: Non-destructive append of text, highlight, underline, ink drawing, and visual signature preserving original body text
- **Backend Integration Tests (`SmartPdfApiIntegrationTest`):**
  - Health endpoint, seeded config, unsigned request rejection (401), purchase verification + acknowledgement + entitlement lookup, RTDN fresh-API refresh + duplicate message idempotency, and purchase restoration
- **Android Instrumented UI Tests (`AppLaunchUiTest`):**
  - Launches `MainActivity`, verifies Home Dashboard tool cards, and navigates to Settings

## 2. Commands
```powershell
# Backend
cd backend/smartpdf-api
$env:JAVA_HOME = "C:\Program Files\Java\jdk-17"
mvn -B test

# Android Unit & PDF Engine Tests
cd ..\..
$env:JAVA_HOME = "C:\Program Files\Java\jdk-17"
.\gradlew.bat testDebugUnitTest :domain:model:test :domain:entitlement:test :domain:usecase:test

# Android Instrumented Tests (with emulator/device connected)
.\gradlew.bat :app:connectedDebugAndroidTest
```
