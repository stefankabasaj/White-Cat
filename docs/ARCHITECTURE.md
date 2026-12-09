# Architecture

## Application structure

White Cat OS uses a modular Spring Boot backend, PostgreSQL and a Next.js frontend. The backend is organized by domain under `com.whitecat.os`: identity, organization, auth, billing, audit, CRM, projects, finance, dashboard, AI, automation and demo data. Security, configuration and common utilities support these modules.

A single deployment keeps transactions and operations manageable while package boundaries separate domain responsibilities.

| Interface or event | Implementation | Responsibility |
|---|---|---|
| `security.PrincipalResolver` | `auth.MembershipPrincipalResolver` | Resolve membership and roles. |
| `organization.SeatLimitProvider` | `billing.SubscriptionService` | Enforce organization seat limits. |
| `OrganizationCreated` | `crm.PipelineBootstrap`, `billing.SubscriptionService` | Initialize the pipeline and subscription in the organization creation transaction. |

## Tenant isolation

Tenant records are scoped by `organization_id`. Composite foreign keys prevent cross-organization relationships. Services derive the organization from the authenticated principal, not client-supplied identifiers. PostgreSQL row-level security is not implemented.

## Authentication

Access tokens are short-lived JWTs stored in browser memory. Refresh tokens are opaque, hashed at rest and delivered through an HttpOnly, SameSite=Lax cookie. Rotation and reuse detection are handled by the API. Refresh and logout require an `X-Requested-With` header.

Membership and roles are resolved from the database on each request. Passwords use BCrypt with cost 12. Login throttling supports local memory or Redis. The frontend treats HTTP 401 as an expired session; invalid current-password submissions return HTTP 400.

## Persistence

Flyway manages the schema and Hibernate validates mappings at startup. Entities use UUID references rather than implicit relationship loading. List queries use JPA specifications, escaped search patterns and allowed sort fields. Dashboard metrics use SQL aggregates.

## Frontend

Next.js serves the UI and proxies `/api/*` to the backend. TanStack Query manages server state; organization-specific caches are cleared when switching organizations or signing out. Shared components and CSS variables provide light and dark themes.

## Business modules

Projects and finance share the tenant-scoped data model. The AI workspace uses a provider interface and persists suggestions for manual approval. Automations use a unique claim per rule and invoice to prevent duplicate tasks. Sample records are explicitly marked and can be removed by administrators.

Payments, email delivery and external integrations are not implemented. See [development status](STATUS.md) for verification gaps and remaining work.
