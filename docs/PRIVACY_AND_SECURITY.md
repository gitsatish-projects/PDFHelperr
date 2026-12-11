# Privacy & Security Architecture

## 1. Zero-Upload Offline PDF Processing
- Every PDF operation runs locally on the Android device via `PdfBox-Android`, Android `PdfRenderer`, `CameraX`, and on-device ML Kit.
- PDFs are accessed via Android Storage Access Framework (`SafFileManager`) and temporary cache files are cleaned up deterministically in `finally` blocks and via `TempFileCleanupWorker`.

## 2. Transport & Secret Hygiene
- Release builds disallow cleartext HTTP (`usesCleartextTraffic` enabled only in `app/src/debug/AndroidManifest.xml`).
- Sensitive backend endpoints (`/subscriptions/verify`, `/subscriptions/restore`, `/entitlements`) validate HMAC-SHA256 request signatures (`X-App-Timestamp`, `X-App-Nonce`, `X-App-Signature`) within a 300-second replay window.
- Purchase tokens are SHA-256 hashed (`TokenHashUtil`) before logging to `purchase_audit_logs` or `rtdn_events`.
- Keystores, service account JSONs, and `.env` secrets are excluded via `.gitignore`.

## 3. Accurate Feature Disclosures
- **Visual Signature vs. Digital Signature:** Visual signatures place a rasterized PNG overlay onto the PDF page; they are **not** cryptographic PKCS#7 signatures.
- **Annotations vs. Redaction:** Highlights, underlines, and ink strokes are appended visually and do **not** permanently remove underlying text streams.
- **OCR Languages:** Only **English (Latin)** and **Hindi (Devanagari)** are enabled and advertised.
