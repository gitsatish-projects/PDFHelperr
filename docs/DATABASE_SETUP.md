# Database Setup & Migrations

## Schema Management
Flyway manages all schema changes automatically on startup from `backend/smartpdf-api/src/main/resources/db/migration/`:
- `V1__init_schema.sql`: Creates `app_config`, `subscription_entitlements`, `purchase_audit_logs`, and `rtdn_events` with indexes on `installation_id`, `status`, and `expiry_time_millis`.
- `V2__seed_default_config.sql`: Seeds default configuration for `com.satiiish.smartpdf`, product `pdfhelperr_premium_monthly`, base plan `monthly-auto-renewing`, and support email `gitsatish@gmail.com`.

Hibernate runs with `spring.jpa.hibernate.ddl-auto=validate`, guaranteeing entity classes always match Flyway migrations.

## Local PostgreSQL via Docker
`backend/smartpdf-api/docker-compose.yml` provisions `postgres:16-alpine` on port `5432` with persistent volume `smartpdf_pgdata` and `pg_isready` health checks.

## Android Room Database
On-device storage (`core/database/SmartPdfDatabase.kt`) stores `recent_documents`, `operation_history`, and `entitlement_cache` with Room schema export enabled (`core/database/schemas/`).
