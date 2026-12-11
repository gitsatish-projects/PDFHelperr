# PDF Engine Evaluation & Selection — PDFHelperr

## 1. Evaluation Criteria
PDFHelperr is a commercial, closed-source, offline-first Android PDF utility targeting Google Play (API 26–36). Every PDF dependency was evaluated against:
1. Android compatibility (`minSdk = 26`, `compileSdk = 36`, `targetSdk = 36`, ART/JVM 17).
2. Commercial-use licensing (must allow closed-source commercial Play Store distribution without copyleft disclosure or per-MAU royalties).
3. Maintenance status and ecosystem stability.
4. API coverage across reading, management, image-to-PDF, annotations, compression, and encryption.
5. File-size, RAM, and large-document streaming behavior on mobile devices.
6. Security surface and known limitations.

---

## 2. Candidate Libraries Evaluated

### A. Android Framework `android.graphics.pdf.PdfRenderer` & `PdfDocument`
- **Android compatibility**: Built-in Android SDK (`minSdk 21+`, well within `minSdk 26`). Zero APK size overhead.
- **Commercial-use licensing**: Apache License 2.0 (Android Open Source Project / PDFium-backed).
- **Maintenance status**: Actively maintained by Google/AOSP (enhanced in Android 15/16).
- **API limitations**:
  - `PdfRenderer` is **read/render-only**. It cannot merge, split, rotate, reorder, extract, delete, encrypt, compress, or extract text across API 26–34.
  - `PdfRenderer` throws `SecurityException` on encrypted PDFs on API < 35 and does not accept a password parameter directly on older API levels.
  - `PdfDocument` can draw Android `Canvas` pages to a new PDF, but cannot edit existing PDFs or manage compression/security.
- **File-size & memory implications**: Native C++ PDFium engine; fast page rasterization and low heap usage when bitmaps are sized to the viewport and recycled properly.
- **Security concerns**: Runs native C++ code in-process; malformed PDFs can throw `IOException`, `SecurityException`, or `IllegalStateException`. Requires pre-validation and defensive exception handling.
- **Known limitations**: Cannot unlock password-protected PDFs natively on API 26–34; must be paired with a Java/Kotlin PDF engine for manipulation and decryption.

### B. `com.tom-roush:pdfbox-android:2.0.27.0` (Apache PDFBox port for Android)
- **Android compatibility**: Supports Android API 19+ through API 36. Pure Java ported for Android (`PDFBoxResourceLoader.init(context)` required once at startup).
- **Commercial-use licensing**: **Apache License 2.0** — fully compatible with closed-source commercial Play Store apps (requires preserving `NOTICE` / Apache 2.0 attribution in About/Open Source Licenses).
- **Maintenance status**: Community-maintained Android port of Apache PDFBox 2.0.27 (mature, widely adopted, deterministic behavior).
- **API limitations**:
  - Supports merge (`PDFMergerUtility`), split/extract/reorder/delete (`PDDocument`/`PDPageTree`), rotate (`PDPage.setRotation`), text extraction (`PDFTextStripper`), metadata (`PDDocumentInformation`), image-to-PDF (`LosslessFactory`/`JPEGFactory`), annotations & content-stream drawing (`PDPageContentStream`, `PDAnnotationTextMarkup`, `PDAnnotationInk`), and encryption/decryption (`StandardProtectionPolicy`, AES-128 & AES-256).
  - Pure-Java `PDFRenderer` is slower than native PDFium for interactive pinch-zoom viewing.
  - Unicode text drawing beyond WinAnsi requires embedding a TrueType font (bundled/system TTF via `PDType0Font.load`) or safe fallback encoding.
- **File-size & memory implications**:
  - Loading large PDFs purely in RAM risks `OutOfMemoryError`.
  - **Mitigation**: Always pass `MemoryUsageSetting.setupTempFileOnly()` (or mixed memory/temp threshold) so page/stream buffers spill to app cache temp files, and clean up temp files deterministically in `finally` blocks.
  - Adds ~4.5 MB to APK/AAB (reduced further by R8 shrinking).
- **Security concerns**:
  - No network access or telemetry.
  - Supports AES-128 and AES-256 (`keyLength = 128` or `256` with `StandardProtectionPolicy`); RC4-40 is avoided.
  - Malformed PDFs can trigger `IOException` or `InvalidPasswordException`; all loads are wrapped in validation + typed domain errors.
- **Known limitations**:
  - Visual signature overlays are graphical page annotations/content, **not** cryptographic PKCS#7 digital signatures.
  - Annotation overlays do **not** permanently redact underlying text streams (explicitly disclosed in UI and docs).

### C. iText 7 / iText Core (Rejected for MVP)
- **License**: AGPL v3 (or paid commercial OEM license).
- **Reason rejected**: AGPL v3 requires open-sourcing the entire commercial Android app unless a paid commercial license is purchased.

### D. MuPDF Android SDK (Rejected for MVP)
- **License**: AGPL v3 (or paid commercial Artifex license).
- **Reason rejected**: Incompatible with closed-source commercial Play Store distribution without an Artifex commercial license.

### E. OpenPDF (Rejected)
- **License**: LGPL / MPL dual license.
- **Reason rejected**: Depends heavily on `java.awt.*` classes unavailable on Android ART.

### F. Commercial SDKs (PSPDFKit / Nutrient / Foxit / Apryse) (Rejected for MVP)
- **Reason rejected**: Proprietary per-MAU / enterprise licensing cost outside MVP scope.

---

## 3. Selected Hybrid Architecture (100% Apache 2.0)

PDFHelperr isolates all PDF libraries behind clean interfaces in `pdfengine/*` so the underlying engine can be swapped later without touching UI or domain layers:

| Module | Underlying Engine | Responsibility |
| :--- | :--- | :--- |
| `pdfengine:viewer` | Android `PdfRenderer` + `PdfBox-Android` | Fast native page rendering, viewport-scaled bitmaps, text extraction for search, temporary unlocked stream rendering for password-protected PDFs |
| `pdfengine:manipulation` | `PdfBox-Android` (`MemoryUsageSetting.setupTempFileOnly()`) | Merge, split by range, rotate, reorder, extract, delete, image-to-PDF, image-stream compression with measurable byte reduction |
| `pdfengine:annotation` | `PdfBox-Android` | Non-destructive append of text notes, highlights, underlines, freehand ink strokes, and visual signature overlays |
| `pdfengine:security` | `PdfBox-Android` (`StandardProtectionPolicy`) | AES-256 / AES-128 password protection, permission flags, password verification, and decryption |
| `pdfengine:validation` | `PdfBox-Android` + Structural Checks | Header (`%PDF-`), catalog/page-tree integrity, non-zero page verification, and output renderability check |
