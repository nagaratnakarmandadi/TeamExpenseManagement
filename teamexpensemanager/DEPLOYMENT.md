# Production Deployment Guide — Team Expense Manager

## 1. Option A: Docker Compose (VPS / VM)
1. Copy `.env.example` to `.env` inside `teamexpensemanager/` and replace `MYSQL_ROOT_PASSWORD`, `APP_JWT_SECRET` (>= 32 chars), and `APP_CORS_ALLOWED_ORIGINS`.
2. Optionally switch receipt storage to S3 / Cloudflare R2 / MinIO:
   ```env
   APP_STORAGE_PROVIDER=s3
   APP_S3_ENDPOINT=https://<account-id>.r2.cloudflarestorage.com
   APP_S3_REGION=auto
   APP_S3_BUCKET=team-receipts
   APP_S3_ACCESS_KEY=...
   APP_S3_SECRET_KEY=...
   APP_S3_PATH_STYLE=true
   ```
3. Optionally enable transactional SMTP emails (`APP_MAIL_ENABLED=true`, `SPRING_MAIL_*`, `APP_FRONTEND_BASE_URL`).
4. Start the stack:
   ```bash
   docker compose up -d --build
   ```
   Flyway automatically executes `V1`–`V3` schema migrations before JPA `validate` runs, and `/actuator/health` verifies readiness.

## 2. Option B: Render (`render.yaml`)
- Connect this GitHub repo as a **Blueprint** or **Web Service** using `teamexpensemanager` as the Root Directory (`./Dockerfile`).
- Supply external MySQL (`SPRING_DATASOURCE_*`), S3/R2 bucket credentials (`APP_S3_*`), and SMTP secrets in Render Environment Variables.
- Health probe path: `/actuator/health`.

## 3. Option C: Railway (`railway.json`)
- Create a Railway service pointing to `teamexpensemanager` + attach Railway MySQL plugin.
- Map `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD` from the MySQL service and set `APP_JWT_SECRET`, `APP_STORAGE_PROVIDER=s3`, and `APP_S3_*`.
- Health probe path: `/actuator/health`.

## 4. Observability & Security Endpoints
- Public liveness/readiness: `GET /actuator/health`, `GET /api/auth/health`
- Admin-only telemetry: `GET /actuator/metrics`, `GET /actuator/prometheus`
- Auth rate limiting: `30` requests / `60s` per client IP on `/api/auth/login`, `/api/auth/register`, `/api/auth/refresh`.
- Token lifecycle: `15m` JWT access tokens + rotating `7d` SHA-256 hashed refresh tokens (`POST /api/auth/refresh`, `POST /api/auth/logout`, `POST /api/auth/logout-all`).
