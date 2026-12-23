# Workbookly Backend

Spring Boot backend for interactive English workbook exercises from PDF units, audio/video media, and versioned JSON configurations.

## Stack

- **Java**: 25 (LTS) (`eclipse-temurin:25-jdk` / `eclipse-temurin:25-jre` in Docker; auto-activated `local-jdk21` Maven profile when compiling on a JDK 21 host)
- **Framework**: Spring Boot 4.1 (`spring-boot-starter-webmvc`, `data-jpa`, `security`, `validation`, `flyway`)
- **Database**: PostgreSQL 17 (schema `app`, managed by Flyway `V1__initial_schema.sql`)
- **Security**: Argon2id password hashing, PostgreSQL-backed sessions (`WB_SESSION`), `XSRF-TOKEN` / `X-XSRF-TOKEN` CSRF protection, RFC 6238 TOTP 2FA (AES-256-GCM encrypted secrets + 10 single-use recovery codes), mandatory 2FA enforcement for `ADMIN` (off in the `local` profile), per-account lockout (`423 ACCOUNT_LOCKED`), IP rate limiting (`429 TOO_MANY_REQUESTS`), HMAC-SHA256 signed file URLs
- **API Contract**: RFC 9457 `application/problem+json` errors and code-first OpenAPI 3.1 (`/v3/api-docs` + Swagger UI `/swagger-ui/index.html`), consumed by `openapi-typescript` (`schema.d.ts`) on the frontend

## Quick Start (Full Docker Stack)

From the parent `Workbookly/` directory:

```bash
docker compose up -d --build
```

- Web UI + API proxy: `http://localhost:3000`
- Swagger UI (`local` profile): `http://localhost:3000/swagger-ui/index.html` (OpenAPI JSON at `http://localhost:3000/v3/api-docs`)
- Backend health check: `GET /actuator/health` → `200 {"status":"UP"}`
- Automatic daily `pg_dump` backups written to `../backups/` (exposed via `GET /api/backups/latest`)
- Demo workbook seeded automatically from `../frontend/demo/everyday-english`

## Local Development (IDE + PostgreSQL in Docker)

1. Start PostgreSQL and the backup container from `Workbookly/`:
   ```bash
   docker compose up -d db db-backup
   ```
   PostgreSQL listens on `127.0.0.1:5433` (`DB_URL=jdbc:postgresql://127.0.0.1:5433/workbookly`).

2. Copy `.env.example` or run with the `local` profile:
   ```bash
   SPRING_PROFILES_ACTIVE=local mvn spring-boot:run
   ```
   Backend listens on `http://localhost:8080` (Swagger UI enabled in `local` profile at `/swagger-ui.html`).

## Running Tests

```bash
mvn test
```

Offline cache execution (Maven 3.6.x):

```bash
mvn -o -llr test
```

## Key Environment Variables

| Variable | Description | `local` Default |
|----------|-------------|-----------------|
| `SPRING_PROFILES_ACTIVE` | `local` or `prod` (`human-logs` optional for console formatting) | `local` |
| `PORT` | HTTP server port | `8080` |
| `DB_URL` | JDBC PostgreSQL URL | `jdbc:postgresql://127.0.0.1:5433/workbookly` |
| `DB_USER` / `DB_PASSWORD` | PostgreSQL credentials | `workbookly` / `workbookly` |
| `APP_COOKIE_SECURE` | `Secure` cookie + HSTS (`true` in `prod`) | `false` |
| `APP_TOTP_ENCRYPTION_KEY` | Base64-encoded 32-byte AES-256-GCM key | dev key in `local` |
| `APP_SIGNED_URL_SECRET` | HMAC-SHA256 secret (≥ 32 bytes) for `/api/files/{token}` | dev secret in `local` |
| `APP_CRON_TOKEN` | Secret token for `/api/internal/**` (`X-Cron-Token` or `Bearer`) | dev token in `local` |
| `APP_ADMIN_USERNAME` | Initial admin username bootstrapped when no admin exists | `admin` |
| `APP_ADMIN_PASSWORD` | Initial admin password (or use `APP_ADMIN_PASSWORD_HASH`) | `AdminPass1234!` |
| `APP_STORAGE_DIR` | Local root directory for uploaded unit PDFs and media | `./books` |
| `APP_BACKUPS_DIR` | Directory scanned for `*.dump` database backups | `./backups` |
| `APP_DEMO_BOOK_DIR` | Directory containing `config.json` + assets for demo seeding | `../frontend/demo/everyday-english` |

## Default User

Besides the admin, the `local` profile creates a regular account without TOTP on startup: `patryk01` / `patryk01`
(`app.default-user` in `application-local.yml`). Other profiles do not create it.

The `local` profile also turns 2FA off (`app.security.totp-required: false`): the admin signs in with the password alone,
even after enabling 2FA. Every other profile keeps it required.

## Background & Internal Maintenance

Periodic cleanup runs automatically every 15 minutes (`ScheduledMaintenanceJob`) and can also be triggered via `X-Cron-Token`:

- `POST /api/internal/demo/reset` — resets demo user answers, checks, and book position + purges expired sessions
- `POST /api/internal/storage/cleanup` — retries deferred `pending_file_deletion` items
- `POST /api/internal/backups/record` — records an external backup timestamp in `backup_record`
