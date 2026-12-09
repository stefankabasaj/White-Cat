# White Cat OS

A multi-tenant business operating system for IT agencies and consultancies.
**Stack:** Java 21 · Spring Boot 3.5 · Spring Security · PostgreSQL 16 + Flyway · Redis (optional) · Next.js 16 · TypeScript · Tailwind 4.

> **Status: early, partly verified.** Read [`docs/STATUS.md`](docs/STATUS.md). The backend has been written
> and its SQL verified, but the Spring Boot code was **never compiled or run** by the author (Maven Central was
> unreachable). Treat it as unverified until `./mvnw verify` passes on your machine.

What works today (once the backend compiles): sign-up with a new organization, login/refresh/logout,
organization switching, members + roles + invitations (and admin-issued password-reset links), plan seat limits, audit log, CRM (companies,
contacts, deals with a Kanban board), projects and tasks (task board), finance (invoices with a status
workflow, expenses, a monthly overview), an AI workspace whose suggestions need human approval (needs an
Anthropic API key; otherwise it says it is not configured), automations (one rule type: an overdue invoice creates a follow-up task, once per invoice), and an executive dashboard computed from real data. Optional
clearly-marked example data can be loaded and removed by admins.

## Prerequisites

* JDK 21 (the Maven Wrapper downloads Maven itself, so Maven needn't be installed)
* Node.js 22+
* Docker (for the integration tests and the one-command stack)
* PostgreSQL 16 only if you run without Docker

## Option A: everything in Docker

```bash
cp .env.example .env
# edit .env: set JWT_SECRET (openssl rand -base64 48) and POSTGRES_PASSWORD
docker compose up --build
```

Open http://localhost:3000, choose **Create an organization**. API docs are off by default; set `OPENAPI_ENABLED=true` to expose http://localhost:8080/swagger-ui.html.

## Option B: local development

```bash
# 1. database
docker run -d --name wc-pg -e POSTGRES_USER=whitecat -e POSTGRES_PASSWORD=whitecat \
  -e POSTGRES_DB=whitecat -p 5432:5432 postgres:16-alpine

# 2. backend (dev profile supplies a dev-only JWT secret; never use it in production)
cd backend
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev     # http://localhost:8080

# 3. frontend (new terminal)
cd frontend
npm install
npm run dev                                               # http://localhost:3000
```

The frontend proxies `/api/*` to `BACKEND_URL` (default `http://localhost:8080`).

## Testing

```bash
# Backend: unit tests + Testcontainers integration tests (needs Docker). RUN THIS FIRST.
cd backend && ./mvnw verify

# Frontend
cd frontend
npm run typecheck && npm run lint && npm test && npm run build
```

Recommended order the first time: `./mvnw -q -DskipTests compile` (surfaces compile errors fast), then
`./mvnw test` (unit tests), then `./mvnw verify` (integration tests).

## Configuration

See [`.env.example`](.env.example). Important: `JWT_SECRET` has **no default** and the backend refuses to
start with fewer than 32 bytes. Set `COOKIE_SECURE=true` behind HTTPS. Use `THROTTLE_MODE=redis` when running
more than one backend instance.

## Layout

```
backend/    Spring Boot modular monolith, Flyway migrations, tests
frontend/   Next.js app (design system in src/components/ui)
docs/       ARCHITECTURE.md, STATUS.md
```
