# PDFHelperr

**PDFHelperr** (`com.satiiish.smartpdf`) is an offline-first commercial Android MVP PDF toolkit built with Kotlin, Jetpack Compose, Material 3, Clean Architecture, and a Java 17 Spring Boot + PostgreSQL monetization verification backend.

## Highlights
- **100% Local PDF Processing:** PDF documents and scanned images are processed on-device via Android Storage Access Framework (SAF) and never uploaded to any backend.
- **No Mandatory Login:** Works immediately offline without user registration.
- **Core PDF Capabilities:**
  - **Reader:** Render pages (`PdfRenderer`), pinch-to-zoom, page jump, text search, document info, encrypted PDF unlock, share, recents & favorites.
  - **Management:** Merge multiple PDFs, split by page ranges (`1-3, 5, 7-9`), rotate, reorder, extract, and delete pages while preserving originals.
  - **Creation:** Image-to-PDF and CameraX Document Scanner with rotation, margin crop, and high-contrast B&W filter.
  - **Editing:** Text notes, highlights, underlines, freehand ink drawing, and handwritten visual signature overlays (clearly distinguished from cryptographic PKCS#7 signatures).
  - **Compression:** Image-stream downsampling & JPEG recompression with measurable byte-reduction verification.
  - **On-Device OCR:** Offline ML Kit text recognition for **English (Latin)** and **Hindi (Devanagari)**.
  - **Security:** AES-128 / AES-256 PDF password protection and decryption.
- **Monetization:** Google Play Billing monthly subscription (`pdfhelperr_premium_monthly` / `monthly-auto-renewing`), server-side Google Play Developer API verification + RTDN, Google AdMob (free tier only, zero ads during editing/signing/processing), and UMP Consent SDK.

## Repository Structure
- `app/`, `core/*`, `domain/*`, `data/*`, `pdfengine/*`, `monetization/*`, `feature/*` — Multi-module Android app
- `backend/smartpdf-api/` — Java 17 Spring Boot 3.4.5 REST API + Flyway PostgreSQL migrations + Docker Compose
- `docs/` — Architecture, build, backend, database, billing, AdMob, security, testing, troubleshooting, release checklist, Play Store listing, and static privacy/support HTML pages
- `.github/workflows/ci-cd.yml` — Automated Android + Backend CI/CD pipeline

## Quick Links
- [Architecture](docs/ARCHITECTURE.md)
- [Feature Implementation Tracker](docs/FEATURE_IMPLEMENTATION_TRACKER.md)
- [Android Build Guide](docs/ANDROID_BUILD_GUIDE.md)
- [Backend Setup Guide](docs/BACKEND_SETUP_GUIDE.md)
- [Release Checklist](docs/RELEASE_CHECKLIST.md)
