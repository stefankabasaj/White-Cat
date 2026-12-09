# White Cat OS

**Maintainer:** [Stefan Kabasaj](https://github.com/stefankabasaj)

White Cat OS is a business management application for agencies and consultancies. Teams can manage clients, sales, projects, invoices and internal operations from a shared workspace.

## Features

- CRM: companies, contacts, deals and a sales pipeline.
- Projects: project tracking, task assignments, priorities and deadlines.
- Finance: invoices, expenses and monthly financial summaries.
- AI workspace: answers based on organization data and task suggestions that require approval.
- Automations: follow-up tasks for overdue invoices.
- Administration: organizations, roles, invitations, seat limits and audit history.

## Technology

Java 21, Spring Boot 3.5, PostgreSQL 16, Flyway, Spring Security, Next.js 16, TypeScript, Tailwind CSS 4 and TanStack Query. Redis is optional for distributed login throttling.

## Getting started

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

## Configuration

See [`.env.example`](.env.example). Use a JWT secret of at least 32 bytes and enable secure cookies over HTTPS. Set `THROTTLE_MODE=redis` for multiple API instances. AI features require `ANTHROPIC_API_KEY`.

## Repository structure

```text
backend/    Spring Boot API, database migrations and tests
frontend/   Next.js application
docs/       Architecture and development status
```

## Project status

The application is under development. The CI pipeline has successfully compiled the backend, run integration and frontend tests, and built the Docker images. Browser-based end-to-end testing against the real API and live AI provider validation remain outstanding. See [development status](docs/STATUS.md) and [architecture](docs/ARCHITECTURE.md).
