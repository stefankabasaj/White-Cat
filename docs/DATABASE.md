# Database model

The backend uses PostgreSQL and Flyway. The diagrams below describe the principal relationships in the schema, with selected later migrations explained in the text. They omit most non-key fields and secondary user references for readability.

## Identity and organization

```mermaid
erDiagram
    USERS ||--o{ MEMBERSHIPS : joins
    ORGANIZATIONS ||--o{ MEMBERSHIPS : includes
    ORGANIZATIONS ||--o{ INVITATIONS : issues
    USERS ||--o{ REFRESH_TOKENS : owns
    ORGANIZATIONS ||--o{ REFRESH_TOKENS : scopes
    ORGANIZATIONS ||--o| SUBSCRIPTIONS : has
    ORGANIZATIONS ||--o{ AUDIT_LOG : records
    USERS ||--o{ PASSWORD_RESETS : receives
    ORGANIZATIONS ||--o{ PASSWORD_RESETS : scopes

    USERS {
        uuid id PK
        string email UK
        uuid credential_version
    }
    ORGANIZATIONS {
        uuid id PK
        string slug UK
    }
    MEMBERSHIPS {
        uuid id PK
        uuid organization_id FK
        uuid user_id FK
        string role
    }
    REFRESH_TOKENS {
        uuid id PK
        uuid user_id FK
        uuid organization_id FK
        uuid credential_version
    }
```

Membership is unique per user and organization. V10 adds credential versions to users and refresh tokens to support revocation. V12 binds password reset links to the target's credential version and closes legacy open links. V13 assigns a family identifier to refresh tokens; existing rows are separate families because historical rotation links were not stored.

## CRM, project delivery and finance

```mermaid
erDiagram
    ORGANIZATIONS ||--o{ COMPANIES : owns
    ORGANIZATIONS ||--o{ CONTACTS : owns
    ORGANIZATIONS ||--o{ PIPELINE_STAGES : defines
    ORGANIZATIONS ||--o{ DEALS : owns
    ORGANIZATIONS ||--o{ PROJECTS : owns
    ORGANIZATIONS ||--o{ TASKS : owns
    ORGANIZATIONS ||--o{ INVOICES : owns
    ORGANIZATIONS ||--o{ INVOICE_ITEMS : owns
    ORGANIZATIONS ||--o{ EXPENSES : owns
    COMPANIES o|--o{ CONTACTS : associated_with
    COMPANIES o|--o{ DEALS : associated_with
    CONTACTS o|--o{ DEALS : associated_with
    PIPELINE_STAGES ||--o{ DEALS : contains
    COMPANIES o|--o{ PROJECTS : associated_with
    PROJECTS ||--o{ TASKS : contains
    COMPANIES o|--o{ INVOICES : associated_with
    PROJECTS o|--o{ INVOICES : associated_with
    INVOICES ||--o{ INVOICE_ITEMS : contains
    PROJECTS o|--o{ EXPENSES : associated_with
```

Business relationships use composite foreign keys such as `(organization_id, project_id)` to constrain references to the same tenant. Optional company and project relationships may be cleared on deletion. Application authorization remains necessary for reads and writes; these constraints do not implement row-level security.

V15 introduces a persistent invoice-number counter for each organization, initialized from existing invoices. Allocation is serialized under the organization lock. Deleting an invoice does not release its number for reuse. Historical numbers deleted before the migration cannot be recovered from the invoice table. This is an application sequence, not a guarantee of regulatory invoicing compliance.

## AI and automations

```mermaid
erDiagram
    ORGANIZATIONS ||--o{ AI_MONTHLY_USAGE : meters
    ORGANIZATIONS ||--o{ AI_REQUESTS : owns
    ORGANIZATIONS ||--o{ AI_ACTIONS : owns
    AI_REQUESTS ||--o{ AI_ACTIONS : proposes
    ORGANIZATIONS ||--o{ AUTOMATION_RULES : owns
    ORGANIZATIONS ||--o{ AUTOMATION_RUNS : owns
    PROJECTS o|--o{ AUTOMATION_RULES : targets
    AUTOMATION_RULES ||--o{ AUTOMATION_RUNS : claims
    TASKS o|--o{ AUTOMATION_RUNS : records
```

V11 seeds monthly counters from recorded requests. Each accepted provider call consumes one reservation in the UTC month of admission, including failures. Automation claims are unique per rule and subject. The subject ID is a logical reference, not a foreign key to invoices. The schema and service code govern which actions may be approved and applied.

V14 adds a tenant-scoped audit index ordered by creation time and ID. Audit pages and dashboard activity use the same ordering so records with identical timestamps have a deterministic sequence.

See the [Flyway migrations](../backend/src/main/resources/db/migration/) for exact definitions, including deletion semantics, indexes, checks and fields omitted here. See [architecture](ARCHITECTURE.md) for the request flow.
