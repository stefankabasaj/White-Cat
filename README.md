![White Cat OS — business operations workspace](assets/white-cat-cover.svg)

# White Cat OS

[![CI](https://github.com/stefankabasaj/White-Cat/actions/workflows/ci.yml/badge.svg)](https://github.com/stefankabasaj/White-Cat/actions/workflows/ci.yml)

White Cat OS is a multi-tenant CRM, project management and invoicing application for agencies and consultancies. Teams can follow a deal from the sales pipeline, assign project tasks and track unpaid invoices. Each organization has its own data, members and permissions.

[Engineering review](docs/REVIEW_GUIDE.md) · [Architecture](docs/ARCHITECTURE.md) · [Database model](docs/DATABASE.md) · [Development status](docs/STATUS.md) · [Deployment checklist](docs/DEPLOYMENT.md) · [CI runs](https://github.com/stefankabasaj/White-Cat/actions)

## Features

- CRM: companies, contacts, deals and a sales pipeline.
- Projects: project tracking, task assignments, priorities and deadlines.
- Finance: invoices, expenses and monthly financial summaries.
- AI workspace: answers based on organization data and task suggestions that require approval.
- Automations: follow-up tasks for overdue invoices.
- Administration: organizations, roles, invitations, seat limits and audit history.

## Technology

Java 21, Spring Boot 4.1, PostgreSQL 16, Flyway, Spring Security, Next.js 16, TypeScript, Tailwind CSS 4 and TanStack Query. Redis is optional for distributed login throttling.

## Engineering decisions

- **Tenant isolation:** requests resolve the organization from the authenticated principal. Tenant-scoped queries constrain access; composite foreign keys constrain tenant-owned relationships. Database row-level security is not implemented.
- **Authentication:** short-lived access tokens, hashed rotating refresh tokens in HttpOnly cookies, database-backed membership checks, credential-version revocation after password changes and optional Redis login throttling.
- **AI with approval:** an LLM provider interface separates model integration from application logic. Proposed tasks require user approval before creation. PostgreSQL tracks monthly request admissions across API instances.
- **Consistency:** invoice, task and deal mutations use row locks; automation claims and eligibility checks prevent duplicate follow-up tasks for a rule and invoice.
- **Application structure:** the backend is a modular monolith, with CRM, projects, finance and administration in one deployable API.

The [architecture guide](docs/ARCHITECTURE.md) includes runtime and AI approval diagrams, with notes on the decisions and their limits.

## Getting started

Use Docker Compose to try the application locally. This repository does not document a public hosted demo.

Requirements: JDK 21, Node.js 22+, Docker and Docker Compose. Maven is provided through the wrapper.

### Docker

```bash
cp .env.example .env
# Set POSTGRES_PASSWORD and JWT_SECRET in .env.
# Generate a JWT secret with: openssl rand -base64 48
docker compose up --build
```

Open http://localhost:3000 and create an organization. Set `OPENAPI_ENABLED=true` to enable Swagger UI at http://localhost:8080/swagger-ui.html.

### Local development

Start PostgreSQL:

```bash
docker run -d --name wc-pg -e POSTGRES_USER=whitecat -e POSTGRES_PASSWORD=whitecat \
  -e POSTGRES_DB=whitecat -p 5432:5432 postgres:16-alpine
```

Start the API:

```bash
cd backend
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```

In another terminal, from the repository root:

```bash
cd frontend
npm ci
npm run dev
```

The frontend runs on port 3000 and proxies API requests to port 8080 by default.

## Tests

Backend (Docker is required for integration tests):

```bash
cd backend
./mvnw verify
```

Frontend:

```bash
cd frontend
npm ci
npm run typecheck
npm run lint
npm test
npm run build
```

The CI backend job publishes JaCoCo coverage and Surefire/Failsafe test reports. Run `./mvnw -Pcoverage verify` from `backend/` to generate the HTML and XML reports locally under `target/site/jacoco/`.

The [dependency security scan](https://github.com/stefankabasaj/White-Cat/actions/workflows/dependency-security.yml) checks Maven and npm dependencies. The [container release workflow](https://github.com/stefankabasaj/White-Cat/actions/workflows/container-release.yml) publishes commit-tagged images only after CI and the dependency scan pass. The frontend image uses `http://backend:8080` as its internal API target. No hosting environment is provisioned by this workflow.

## Configuration

See [`.env.example`](.env.example). Use a JWT secret of at least 32 bytes and enable secure cookies over HTTPS. Set `THROTTLE_MODE=redis` for multiple API instances. The AI workspace is optional. Set both `ANTHROPIC_API_KEY` and `AI_MODEL` to enable the provider. Choose a supported model ID from your provider account. Other workspace features do not require an API key.

## Repository structure

```text
backend/    Spring Boot API, database migrations and tests
frontend/   Next.js application
docs/       Architecture and development status
```

## Project status

The application is under development. The [CI run at `7693296`](https://github.com/stefankabasaj/White-Cat/actions/runs/48817849301) passed 136 Java tests (44 unit and 92 integration), 44 frontend tests, frontend build checks, the dependency audit and Docker/Chromium smoke tests. Check the current CI run before using the latest revision; broader browser coverage, live AI provider validation and production operational checks remain outstanding. See [development status](docs/STATUS.md) and [architecture](docs/ARCHITECTURE.md).

[Stefan Kabasaj](https://github.com/stefankabasaj) · [Website](https://stefankabasaj.me)
