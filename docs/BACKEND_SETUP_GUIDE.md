# Spring Boot Backend Setup Guide (`backend/smartpdf-api`)

## Stack
- Java 17, Spring Boot 3.4.5, Spring Data JPA, Spring Security, Flyway, PostgreSQL 16, Google Play AndroidPublisher API v3

## Local Startup with Docker Compose
```powershell
cd backend/smartpdf-api
docker compose up -d --build
```
Verify health:
```powershell
Invoke-RestMethod http://localhost:8080/actuator/health
Invoke-RestMethod http://localhost:8080/api/v1/config
```

## Running Tests Locally (Maven + JDK 17)
```powershell
cd backend/smartpdf-api
$env:JAVA_HOME = "C:\Program Files\Java\jdk-17"
mvn -B test
```

## Required Production Environment Variables
| Variable | Purpose |
| :--- | :--- |
| `SPRING_DATASOURCE_URL` | PostgreSQL JDBC URL (`jdbc:postgresql://host:5432/smartpdf`) |
| `SPRING_DATASOURCE_USERNAME` | Database username |
| `SPRING_DATASOURCE_PASSWORD` | Database password |
| `APP_CLIENT_HMAC_SECRET` | Shared HMAC-SHA256 key matching Android release `SMARTPDF_PROD_HMAC_SECRET` |
| `GOOGLE_RTDN_VERIFICATION_TOKEN` | Secret token verified on Pub/Sub push `POST /api/v1/google/rtdn?token=...` |
| `GOOGLE_PLAY_SERVICE_ACCOUNT_PATH` or `GOOGLE_PLAY_SERVICE_ACCOUNT_JSON` | Google Cloud Service Account JSON with Google Play Android Developer API permissions |
| `PRIVACY_POLICY_URL` / `SUPPORT_URL` | Public HTTPS links returned in `/api/v1/config` |
