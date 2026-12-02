# Team Expense Management Suite

A multi-tenant **Spring Boot 4 + React 19 + MySQL 8** SaaS application for managing shared team expenses, custom splits, manager approvals, receipt attachments (local disk or S3/Cloudflare R2/MinIO), greedy debt simplification with UPI QR deep-links, audit trails, and CSV/PDF reports.

---

## Architecture Overview

```mermaid
flowchart LR
    UI["React 19 + Vite SPA<br/>(HashRouter + Recharts + QRCode)"] -->|"Bearer JWT + Auto-Refresh"| RL["AuthRateLimitFilter<br/>(IP Fixed Window -> 429)"]
    RL --> JWT["JwtAuthenticationFilter<br/>(JWT + tokenVersion check)"]
    JWT --> API["Spring Boot 4 REST API<br/>(RBAC + Multi-Tenant Isolation)"]
    API --> DB[("MySQL 8.0<br/>Flyway V1–V3 Migrations")]
    API --> OBJ["ReceiptStorageProvider<br/>(Local Disk | S3 / R2 SigV4)"]
    API --> MAIL["NotificationEmailService<br/>(@Async SMTP HTML Alerts)"]
    API --> OBS["Actuator + Prometheus<br/>(/actuator/health, metrics, ECS logs)"]
```

### Core Capabilities

- **Multi-Tenant Organizations & RBAC:** Isolated tenant workspaces (`organizations71`) with invite-code onboarding, `ADMIN` / `MANAGER` / `MEMBER` / `VIEWER` roles, and strict server-side `@PreAuthorize` enforcement (`AccessControlService`).
- **Rotating Refresh Tokens & Revocation:** Short-lived JWT access tokens paired with SHA-256 hashed 256-bit refresh tokens (`refresh_tokens71`), automatic reuse detection, per-user `token_version` invalidation (`/api/auth/logout-all`, `/api/auth/change-password`), and seamless silent refresh in the React Axios interceptor.
- **Smart Expense Splitting & Approvals:** Supports `EQUAL`, `EXACT`, and `PERCENTAGE` splits (`ROUND_HALF_UP`), vendor/GSTIN/invoice tracking, and manager approval/rejection workflows (`PENDING` / `APPROVED` / `REJECTED`).
- **Debt Simplification & UPI Pay:** Net balance calculation + greedy min-cash-flow settlement solver generating `upi://pay?...` deep links & scannable QR codes, plus one-click settlement reminder emails (`POST /api/v1/settlements/event/{eventId}/remind`).
- **Pluggable Receipt Storage (`local` / `s3`):** Zero-SDK Java `HttpClient` + AWS SigV4 (`AWS4-HMAC-SHA256`) implementation (`S3ReceiptStorageProvider`) compatible with AWS S3, Cloudflare R2, and MinIO alongside `LocalReceiptStorageProvider`.
- **Database Migrations & Observability:** Versioned Flyway SQL migrations (`V1`–`V3`) with Hibernate `ddl-auto=validate`, Spring Boot Actuator (`/actuator/health`, `/actuator/metrics`, `/actuator/prometheus`), IP brute-force protection on `/api/auth/*`, and ECS JSON structured logging in production.

---

## Database Schema (Flyway Migrations)

| Migration | Tables / Changes |
| --- | --- |
| `V1__init_schema.sql` | Baseline schema: `organizations71`, `user71`, `event71`, `event_members`, `expenses71`, `expense_splits71`, `expense_attachments71`, `settlements71`, `event_invitations71`, `audit_logs71` |
| `V2__add_attachment_storage_provider.sql` | Adds `storage_provider` (`local` / `s3`) to `expense_attachments71` |
| `V3__add_refresh_tokens_and_token_version.sql` | Creates `refresh_tokens71` and adds `token_version` to `user71` |

---

## Key API Endpoints

| Domain | Endpoints |
| --- | --- |
| **Auth & Sessions** | `POST /api/auth/register`, `POST /api/auth/login`, `POST /api/auth/refresh`, `POST /api/auth/logout`, `POST /api/auth/logout-all`, `GET /api/auth/me`, `POST /api/auth/change-password` |
| **Organizations** | `GET /api/v1/organizations/current`, `PUT /api/v1/organizations/current` |
| **Events & Budgets** | `GET/POST /api/v1/events`, `GET/PUT /api/v1/events/{id}`, `PATCH /api/v1/events/{id}/status`, `GET /api/v1/events/{id}/budget-summary`, `POST/DELETE /api/v1/events/{id}/members/{userId}` |
| **Expenses & Receipts** | `GET/POST/PUT/DELETE /api/expenses`, `PATCH /api/expenses/{id}/approval`, `POST/GET/DELETE /api/expenses/{id}/attachments` |
| **Balances & Settlements** | `GET /api/v1/events/{id}/balances`, `GET /api/v1/events/{id}/suggested-settlements`, `POST /api/v1/settlements`, `POST /api/v1/settlements/event/{id}/remind` |
| **Invitations & Audit** | `POST/GET /api/v1/events/{id}/invitations`, `GET /api/v1/invitations/my`, `POST /api/v1/invitations/{token}/accept\|decline`, `GET /api/v1/audit-logs` |
| **Reports & Telemetry** | `GET /api/v1/reports/summary`, CSV/PDF exports under `/api/v1/reports/**`, `GET /actuator/health`, `GET /actuator/metrics` (`ADMIN`), `GET /actuator/prometheus` (`ADMIN`) |

Interactive OpenAPI documentation is available locally at `http://localhost:9191/swagger-ui.html` (disabled by default in `prod` unless `SPRINGDOC_SWAGGER_UI_ENABLED=true`).

---

## Local Development

### Prerequisites
- Java 21+, Maven Wrapper (`mvnw` / `mvnw.cmd`)
- Node.js 20+ & npm
- MySQL 8.0 (`expenses` schema on `localhost:3306`, default `root`/`root` overridable via env vars)

### 1. Run Backend (Spring Boot + Flyway)
```bash
cd teamexpensemanager
./mvnw spring-boot:run
```

### 2. Run Frontend (React + Vite)
```bash
cd teamexpensemanager/frontend
npm ci
npm run lint
npm run build   # builds static assets into ../src/main/resources/static
npm run dev     # Vite dev server on http://localhost:5173
```

### Seeded Demo Accounts (`DataInitializer`)
| Role | Email | Password |
| --- | --- | --- |
| `ADMIN` | `admin@team.io` | `password123` |
| `MANAGER` | `manager@team.io` | `password123` |
| `MEMBER` | `alice@team.io` | `password123` |

---

## Testing & Quality Gates

- **Backend Unit & MySQL Integration Suite:**
  ```bash
  cd teamexpensemanager
  SPRING_JPA_HIBERNATE_DDL_AUTO=validate ./mvnw -B test
  ```
- **Frontend Lint (`oxlint`) & Production Bundle:**
  ```bash
  cd teamexpensemanager/frontend
  npm run lint && npm run build
  ```
- **Playwright End-to-End Suite (against running Spring Boot server):**
  ```bash
  cd teamexpensemanager/frontend
  npm run test:e2e
  ```
- **CI/CD:** `.github/workflows/ci.yml` executes frontend lint/build, backend unit + MySQL 8.0 integration tests (`ddl-auto=validate`), and production multi-stage Docker image builds on every push/PR to `master` and `main`.

---

## Docker & Cloud Deployment

Multi-stage Docker builds bundle the Vite frontend inside the Spring Boot executable JAR running as a non-root `appuser` (`teamexpensemanager/Dockerfile`):

```bash
cd teamexpensemanager
cp .env.example .env
# Edit .env with strong MYSQL_ROOT_PASSWORD, APP_JWT_SECRET (>=32 chars), S3 & SMTP credentials
docker compose up -d --build
```

Ready-to-deploy cloud manifests are included in `teamexpensemanager/`:
- **Render:** [`teamexpensemanager/render.yaml`](teamexpensemanager/render.yaml)
- **Railway:** [`teamexpensemanager/railway.json`](teamexpensemanager/railway.json)
- **Step-by-step cloud guide:** [`teamexpensemanager/DEPLOYMENT.md`](teamexpensemanager/DEPLOYMENT.md)
