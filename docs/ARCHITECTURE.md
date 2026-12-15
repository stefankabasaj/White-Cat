# Architecture

[Database model](DATABASE.md) · relational schema and constraints.

## Application structure

White Cat OS uses a modular Spring Boot backend, PostgreSQL and a Next.js frontend. The backend is organized by domain under `com.whitecat.os`: identity, organization, auth, billing, audit, CRM, projects, finance, dashboard, AI, automation and demo data. Security, configuration and common utilities support these modules.

The backend runs as one process. Domain modules share PostgreSQL transactions where needed, without requiring separate service deployments.

| Interface or event | Implementation | Responsibility |
|---|---|---|
| `security.PrincipalResolver` | `auth.MembershipPrincipalResolver` | Resolve membership and roles. |
| `organization.SeatLimitProvider` | `billing.SubscriptionService` | Enforce organization seat limits. |
| `OrganizationCreated` | `crm.PipelineBootstrap`, `billing.SubscriptionService` | Initialize the pipeline and subscription in the organization creation transaction. |

## Runtime overview

```mermaid
flowchart LR
    User["Workspace member"] --> Web["Next.js UI"]
    Web -->|"/api/* proxy"| API["Spring Boot API"]
    API --> Auth["Identity · auth · organization"]
    API --> CRM["CRM · projects · finance"]
    API --> AI["AI workspace"]
    API --> Jobs["Automations"]
    Auth --> DB[("PostgreSQL · tenant-scoped data")]
    CRM --> DB
    AI --> DB
    Jobs --> DB
    Auth --> Cache[("Redis · optional shared throttle")]
    AI --> Provider["Configured LLM provider"]
```

The modules above are packages in one backend process, not independent services. PostgreSQL is the system of record; Redis is optional for distributed login throttling. The provider receives selected organization context only when an AI request is made. A committed PostgreSQL reservation enforces the monthly request allowance across API instances before the provider call.

## Tenant boundary and AI approval

```mermaid
sequenceDiagram
    participant U as Workspace member
    participant W as Next.js
    participant A as Spring Boot
    participant D as PostgreSQL
    participant L as LLM provider
    U->>W: Ask for help
    W->>A: Authenticated request
    A->>D: Resolve current membership and scoped context
    A->>L: Send selected context and question
    L-->>A: Reply or proposed task
    A->>D: Persist suggestion
    A-->>W: Return suggestion
    U->>W: Approve suggestion
    W->>A: Approval request
    A->>D: Check scope and apply approved action
    A-->>W: Return result
```

This is the proposed-task path; ordinary AI responses do not require approval. The approval step is a business control, not a substitute for authorization or provider privacy review.

## Workspace boundaries in practice

| Operation | Control | Remaining limitation |
| --- | --- | --- |
| Read or change a client record | Tenant-scoped queries and membership checks | No database row-level security |
| Change an invoice | Transaction and invoice row lock | No optimistic version supplied by the client |
| Ask the AI workspace a question | Scoped context and monthly request allowance | Live provider behavior and privacy review remain outstanding |
| Create a task from an AI suggestion | Explicit approval and authorization check | Approval does not replace access control |
| Run an overdue-invoice automation | Unique claim for each rule and invoice | Broader concurrency and capacity testing remains outstanding |

For the implementation, start with [MembershipPrincipalResolver](../backend/src/main/java/com/whitecat/os/auth/MembershipPrincipalResolver.java), [InvoiceService](../backend/src/main/java/com/whitecat/os/finance/InvoiceService.java) and [AutomationService](../backend/src/main/java/com/whitecat/os/automation/AutomationService.java). See the [development status](STATUS.md) for recorded tests and known limitations.

## Tenant isolation

Tenant records are scoped by `organization_id`. Composite foreign keys constrain relationships between tenant-owned records. Services derive the organization from the authenticated principal, not client-supplied identifiers. PostgreSQL row-level security is not implemented.

## Authentication

Access tokens are short-lived JWTs stored in browser memory. Refresh tokens are opaque, hashed at rest and delivered through an HttpOnly, SameSite=Lax cookie. Rotation keeps the same refresh-token family; logout revokes that family under a user row lock. Reuse of a nonexpired revoked token outside the grace period still revokes refresh tokens for the credential version. Logout does not cancel already-issued access tokens. Refresh and logout require an `X-Requested-With` header.

Membership, account status, role and credential version are resolved in one database query per bearer-authenticated request. Password changes and resets rotate the credential version; subsequent requests using old access or refresh tokens are rejected. Password reset links are bound to the target account's credential version and checked under the user row lock. Requests already in progress are not canceled. Passwords use BCrypt with cost 12. Login throttling supports local memory or Redis. The frontend attempts a shared refresh after an authenticated HTTP 401 and retries only within the original workspace. Invalid current-password submissions return HTTP 400.

## Persistence

Flyway manages the schema and Hibernate validates mappings at startup. Entities use UUID references rather than implicit relationship loading. List queries use JPA specifications, escaped search patterns and allowed sort fields. Dashboard and finance summaries use SQL aggregates in repeatable-read transactions. Invoice, task and deal mutations acquire row locks; clients do not yet submit optimistic version checks.

## Frontend

Next.js serves the UI and proxies `/api/*` to the backend. TanStack Query manages server state; organization-specific caches are cleared when switching organizations or signing out. Shared components and CSS variables provide light and dark themes.

## Business modules

Projects and finance share the tenant-scoped data model. The AI workspace uses a provider interface and persists suggestions for manual approval. Automations use a unique claim per rule and invoice to prevent duplicate tasks. Sample records are explicitly marked and can be removed by administrators.

Payments, email delivery and external integrations are not implemented. See [development status](STATUS.md) for verification gaps and remaining work.
