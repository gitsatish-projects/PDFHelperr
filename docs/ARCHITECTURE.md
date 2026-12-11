# PDFHelperr Architecture

## 1. Clean Architecture & Module Graph
PDFHelperr separates UI, domain business rules, data persistence, PDF engine implementations, and monetization:

- **`domain/*`** (Pure Kotlin JVM — zero Android dependencies)
  - `domain:model` — Immutable domain models, typed `PdfAppError`, `PdfPageRangeParser`, `BillingConstants`
  - `domain:repository` — Repository contracts (`PdfOperationsRepository`, `DocumentHistoryRepository`, `EntitlementRepository`, `RemoteConfigRepository`, `SettingsRepository`)
  - `domain:entitlement` — `EntitlementEvaluator` (bounded offline grace window, expiry verification, ad-free checks)
  - `domain:usecase` — Single-responsibility use cases with validation & history auditing
- **`core/*`**
  - `core:common` — Coroutine dispatchers, file-size/date formatters, filename sanitizer
  - `core:ui` — Material 3 Light/Dark theme, shared components (`PdfToolCard`, `EmptyStateView`, `OperationSuccessCard`, `DocumentItemCard`)
  - `core:database` — Room (`SmartPdfDatabase`, `RecentDocumentDao`, `OperationHistoryDao`, `EntitlementCacheDao`, exported schemas)
  - `core:datastore` — Preferences DataStore (`themeMode`, anonymous `installationId`, remote config cache, interstitial cooldown)
  - `core:security` — `EncryptedSharedPreferences` (`AES256_GCM`) + HMAC-SHA256 request signing helper
  - `core:network` — Retrofit + Kotlinx Serialization + OkHttp + `RequestSigner`
  - `core:filemanager` — `SafFileManager` (SAF `DocumentFile`, `ParcelFileDescriptor`, `FileProvider`, atomic temp-to-SAF writes)
  - `core:testing` — Real PDF fixture generator (`PdfTestFixtures`)
- **`pdfengine/*`** (Library-isolated Apache 2.0 PDF layer — see [PDF_ENGINE_EVALUATION.md](PDF_ENGINE_EVALUATION.md))
  - `pdfengine:validation` — Structural & header (`%PDF-`) validation
  - `pdfengine:viewer` — Native `PdfRenderer` + `PdfBox-Android` metadata & text search
  - `pdfengine:manipulation` — Merge, split, organize/rotate/reorder/delete, image-to-PDF, image-stream compression
  - `pdfengine:annotation` — Non-destructive text, highlight, underline, ink strokes, visual signature overlay
  - `pdfengine:security` — AES-128 / AES-256 `StandardProtectionPolicy` lock/unlock
- **`data/*`** — `data:mapper`, `data:local`, `data:remote`, `data:repository` (includes on-device ML Kit OCR for Latin & Devanagari)
- **`monetization/*`** — `monetization:consent` (Google UMP), `monetization:ads` (AdMob gated by entitlement & cooldown), `monetization:billing` (Play Billing 8.0.0)
- **`feature/*`** — 12 Jetpack Compose MVVM feature modules (`home`, `viewer`, `merge`, `split`, `compress`, `scanner`, `ocr`, `editor`, `security`, `subscription`, `settings`, `history`)
- **`app`** — Hilt `@HiltAndroidApp`, WorkManager (`EntitlementSyncWorker`, `TempFileCleanupWorker`), `MainActivity`, `PdfHelperrNavHost`

## 2. Backend Architecture (`backend/smartpdf-api`)
Java 17 + Spring Boot 3.4.5 + PostgreSQL 16 + Flyway:
- `GET /api/v1/config` — Remote app config & billing IDs
- `POST /api/v1/subscriptions/verify` — HMAC-signed client request -> Google Play Developer API `subscriptionsv2.get` + acknowledge -> PostgreSQL `subscription_entitlements`
- `POST /api/v1/subscriptions/restore` — Re-associates Play account purchases to a new `installationId`
- `GET /api/v1/entitlements` — HMAC-signed entitlement check
- `POST /api/v1/google/rtdn` — Pub/Sub push handler; logs idempotently by `messageId` and **always queries Google Play Developer API** for authoritative state
- `GET /actuator/health` — Readiness/liveness monitoring
