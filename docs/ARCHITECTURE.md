# Architecture and decisions

## Shape: a modular monolith

One Spring Boot application, one PostgreSQL database, one Next.js frontend. Modules are Java packages
under `com.whitecat.os` (`identity`, `organization`, `auth`, `billing`, `audit`, `crm`, `dashboard`,
`demo`, plus `security`, `config`, `common`). A monolith keeps transactions, deployment and local
development simple for a product that is still finding its shape; package boundaries keep a later split
possible.

To avoid package cycles, dependencies between modules go through small ports:

| Port (owner) | Implemented by | Why |
|---|---|---|
| `security.PrincipalResolver` | `auth.MembershipPrincipalResolver` | The security filter needs role/membership without depending on `auth`. |
| `organization.SeatLimitProvider` | `billing.SubscriptionService` | Organizations enforce seat limits without depending on billing. |
| `OrganizationCreated` event (synchronous) | `crm.PipelineBootstrap`, `billing.SubscriptionService` | New organizations get a pipeline and subscription in the same transaction. |

## Tenancy

Shared schema, `organization_id` on every tenant table. Composite foreign keys
`(organization_id, x_id)` mean the **database itself** rejects a row pointing at another tenant's record.
Services always take the organization from the authenticated principal (`CurrentUser.organizationId()`),
never from request bodies or paths. Defence in depth with PostgreSQL row-level security is planned.

## Authentication and authorization

* Access token: JWT (HS256, 15 min), carries only user id + organization id, kept in browser memory.
* Refresh token: opaque 256-bit random value, stored as a SHA-256 hash, delivered as an HttpOnly
  `SameSite=Lax` cookie scoped to `/api/auth`. Rotated on use; presenting an already-used token revokes
  the whole token family (reuse detection) after a short configurable grace window for racing tabs.
  Refresh/logout require a custom `X-Requested-With` header as a CSRF guard.
* Roles are **not** put in the token. They are re-read from `memberships` on each request, so removing a
  member or changing a role takes effect immediately.
* Passwords: BCrypt (strength 12), 10–72 characters; login does equal work for unknown emails (timing)
  and is throttled per account/IP (memory by default, Redis optional).
* 401 means "session expired"; wrong current-password inputs return 400 so the client does not sign out.

## Data access

Flyway owns the schema; Hibernate runs with `ddl-auto: validate`. UUID primary keys. Entities hold raw UUID
foreign keys instead of `@ManyToOne` graphs (no lazy-loading surprises, explicit tenant scoping).
Lists use JPA Specifications with escaped `LIKE` and whitelisted sort keys. The dashboard uses plain SQL
aggregates (`NamedParameterJdbcTemplate`) so each KPI is one cheap query.

## Frontend

Next.js App Router, React, Tailwind 4 design tokens (CSS variables; light and dark). `/api/*` is proxied
by Next.js to the backend so the refresh cookie is first-party and no CORS is needed in production.
Server state is TanStack Query, keyed by organization id and cleared on organization switch/logout so one
tenant's data cannot linger on screen. UI primitives are small and local (native `<dialog>` for sheets and
confirmations). Charts are plain HTML/CSS bars: no chart library until a chart needs more than that.

## Product honesty rules applied

No mock endpoints or hardcoded metrics. Anything computed is computed from rows. Seeded sample data is
flagged in the database (`demo` column) and in the UI, and can be removed in one click. Unbuilt modules are
absent from navigation rather than faked.

## How the planned modules plug in

* **Projects / Finance:** new packages with their own migrations; they may reference `crm.Company` ids via
  the same composite-FK pattern, and publish figures to `dashboard` through a read-only query port.
* **AI Workspace:** an `ai` package behind a provider interface; every action that changes data is stored as
  a *proposed action* and only executes after an authorized user approves it (audit-logged).
* **Automations:** a rules table plus a scheduler; actions reuse the same service layer (and permission
  checks) as the UI.
* **Integrations / payments:** webhooks received through a dedicated controller with signature verification.
