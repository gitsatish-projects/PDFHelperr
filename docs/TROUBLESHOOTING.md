# Troubleshooting Guide

## 1. Gradle Fails with Java 8 / Unsupported Class File Version
- Ensure `JAVA_HOME` points to JDK 17 (`C:\Program Files\Java\jdk-17` on Windows) before running `gradlew.bat` or `mvn`.

## 2. `PdfBox-Android` Missing Glyphs / Resource Warning
- `PDFBoxResourceLoader.init(applicationContext)` must run once in `PdfHelperrApp.onCreate()` (or before Robolectric tests).

## 3. Emulator Cannot Reach Local Spring Boot Backend
- `debug` builds target `http://10.0.2.2:8080/`, which routes Android Emulator traffic to host `localhost:8080`. Ensure `docker compose up -d` or `mvn spring-boot:run` is running on port 8080.

## 4. `CompressionNotEffective` Error When Compressing Text-Only PDFs
- PDFHelperr refuses to overwrite or save a larger file when recompression does not reduce byte size. Text-only vector PDFs are already compact; compression primarily benefits scanned or image-heavy PDFs.

## 5. `GOOGLE_PLAY_CREDENTIALS_NOT_CONFIGURED` (503) on Backend Verify
- Set `GOOGLE_PLAY_SERVICE_ACCOUNT_PATH` or `GOOGLE_PLAY_SERVICE_ACCOUNT_JSON` in backend environment variables before calling `/api/v1/subscriptions/verify` against live Google Play tokens.
