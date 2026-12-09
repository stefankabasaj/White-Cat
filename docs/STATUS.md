# Development status

Historical verification and outstanding development work.

## CI verification

GitHub Actions run [48347686344](https://github.com/stefankabasaj/White-Cat/actions/runs/48347686344) passed the backend, frontend and Docker jobs at revision `d59d6a7`. This confirms a successful Maven verification and Docker image build at that revision. Later changes require their own CI runs. Browser end-to-end testing against the real API and live AI provider validation remain outstanding.

The following sections preserve earlier development checks; references to unavailable Maven access or an uncompiled backend describe that earlier environment, not the successful CI baseline.

The backend (Java 21 / Spring Boot) was written in an environment where Maven Central was
unreachable (egress policy), so **no Spring/Java code has been compiled or run**. The checks listed below were limited to isolated utilities, SQL and frontend behavior. Do not treat any component as production-ready.

## Recorded verification

| Area | How it was verified |
|---|---|
| Flyway migrations V1–V8 | Applied in order to a real PostgreSQL 16 (as plain SQL with psql, **not** through Flyway itself); constraints, composite tenant FKs, indexes created without error. |
| Finance SQL | The three summary statements of `FinanceSummaryService` (kept in `src/test/sql/finance_queries.sql`) were run against seeded invoices/expenses with a second tenant present: totals (rounded per line), outstanding/overdue/received figures and the 6-month series were correct and the other tenant was excluded. 12 hostile inserts into the finance tables (duplicate number, due before issue, paid without `paid_at`, bad status, cross-tenant project/invoice reference, zero/negative quantity, price or amount, bad category) were all rejected; deleting an invoice cascaded to its items. |
| AI workspace: pure Java | `AiContextFormatter`, `AnthropicResponseParser` and `AiProposals` were compiled with the real JDK 21 and Jackson 2.16 and their 13 test methods (`AiContextFormatterTest`, `AnthropicResponseParserTest`, `AiProposalsTest`) were **run**, using tiny local stand-ins for JUnit/AssertJ (not the real libraries). All 13 pass: records cannot close the `<data>` block, malformed or hostile model output is rejected, proposals for another organization's or a made-up project are dropped. |
| AI workspace: SQL | Migration V6 applied on PostgreSQL 16; 8 hostile inserts rejected (bad status, negative tokens, cross-tenant request, bad action type, status/decision mismatches, bad priority); the "first decision wins" update affected 1 row then 0; deleting a request cascaded to its proposals. The four context queries (`src/test/sql/ai_context_queries.sql`) returned only the asking organization's rows for two tenants. |
| Automations: SQL and pure Java | Migration V7 applied on PostgreSQL 16 (plain SQL via psql). Hostile inserts rejected (unknown trigger, days outside 0–365, bad priority, cross-tenant project, cross-tenant run). The claim `INSERT ... ON CONFLICT (rule_id, subject_id) DO NOTHING` inserted once then 0 rows; the candidate query returned only SENT invoices at or past the day threshold that were not yet claimed (drafts, too-recent and claimed ones excluded); deleting a rule's project kept the rule and nulled its project (paused); deleting a rule cascaded its runs. `AutomationTemplates` + its 5 tests compiled with JDK 21 and **run** with the local JUnit/AssertJ stand-ins. The engine itself (Spring, transactions, JDBC) was **not** run. |
| Password reset: SQL | Migration V8 applied on PostgreSQL 16: a second open link for the same user, a duplicate token hash and an expiry before creation were rejected; the redeem lookup excluded closed links; the atomic close updated 1 row then 0; deleting the user removed its links (`src/test/sql` has the automation script; the V8 checks were run ad hoc). |
| Dashboard SQL | The six text blocks in `DashboardService.java` were extracted verbatim and executed on PostgreSQL 16 against seeded data (open/won/lost/overdue/stalled deals and a second tenant). Results were correct and the other tenant's rows were excluded. |
| Java syntax | `javac` parse-only check over the sources (syntax only, **not** type-checking or symbol resolution, since dependencies were unavailable). |
| Dependency-free classes | `Texts` (slug/escape helpers) and `Tokens` compiled and run standalone; this found and fixed a slug transliteration bug. |
| Maven Wrapper | Script logic exercised offline. The real distribution download from Maven Central was **not** tested. |
| Frontend | `npm run typecheck`, `npm run lint`, `npm run build` (Next.js 16, 10 routes) all pass. `npm test`: 25 unit/component tests pass (formatting, API client incl. single-flight token refresh and error parsing, DataTable states, form primitives). |
| Database attack tests | 20+ hostile statements against the migrated schema on PostgreSQL 16: cross-tenant deal/contact/stage references, negative amounts, invalid enums, uppercase emails, bad currency, duplicate stage names/tokens/open invites/memberships, OWNER invitations. All rejected by constraints. Org deletion cascades; deleting a company keeps its deals (set null); a stage with deals cannot be deleted. |
| UI in a real browser (Chromium, against a throwaway mock of the API contract kept **outside** the repo) | 29 scenarios (plus 21 for Automations: list, run now, toggle, create/edit/delete, paused rule, validation, server errors, read-only member, empty/error states): auth redirect, wrong password, session restore from cookie, no tokens in web storage, dark mode, 500 error + retry, empty state, board drag-drop with optimistic update and rollback on rejection, create-deal validation, list search, server field errors, invitation link, seat meter, org switch, logout, 375px mobile layout and drawer, register validation/conflict, no unexpected console errors. All pass. This proves the UI logic, **not** the real backend. |
| API contract consistency (static) | Every frontend TypeScript type matches the field names of its Java DTO record, and every endpoint the frontend calls exists in a Spring controller. All internal Java imports resolve; every JPA entity column exists in the migrations. |
| `docker compose config` | Compose file is syntactically valid (it refuses to start without `JWT_SECRET` and `POSTGRES_PASSWORD` by design). |

## Outstanding verification at the initial development stage

* **All Spring Boot code** (135 main Java files): compilation, bean wiring, Spring Security configuration,
  JPA mappings vs. `ddl-auto: validate`, JWT handling, refresh rotation/reuse detection, Redis throttle,
  OpenAPI generation.
* **All backend tests** (115 test methods): 10 plain unit test classes and 11 Testcontainers integration
  suites (`AuthFlowIT`, `RolesAndInvitationsIT`, `TenantIsolationIT`, `CrmFlowIT`, `ProjectFlowIT`, `FinanceFlowIT`,
  `AiFlowIT`, `AiLimitIT`, `AiNotConfiguredIT`, `AutomationFlowIT`, `PasswordResetIT`). Exception: the 13 tests in the three pure-Java AI test classes and the 5 in `AutomationTemplatesTest` were run (see Verified).
  They have never run.
  They are written to run on your machine/CI, where Maven Central and Docker are available.
* **Docker images** (`backend/Dockerfile`, `frontend/Dockerfile`) and the full `docker compose up` stack.
* **End-to-end behaviour of the frontend against the real backend.** The UI was type-checked, linted,
  built and unit-tested, but never driven against a running API (no backend could run here), and was
  not visually inspected in a browser.
* **GitHub Actions workflow** (`.github/workflows/ci.yml`).
* `mvnw.cmd` (Windows wrapper).

Run the backend build and test suite with Maven access before relying on the application.
The run order in the README is designed so such failures surface early.

## Implemented features

* **Identity and tenancy:** register (creates organization + owner), login, rotating refresh tokens with
  reuse detection, logout, switch organization, profile, change password (revokes other sessions).
* **Organization management:** settings, members, role changes with last-owner protection, leave/remove,
  invitations (token shown once as a link; hashed at rest), seat limits per plan.
* **RBAC:** OWNER > ADMIN > MEMBER > VIEWER, enforced with `@PreAuthorize`; role and membership re-read
  from the database on every request so revocation is immediate.
* **Tenant isolation:** `organization_id` on every table with composite foreign keys; every service
  scopes by the authenticated organization.
* **CRM:** companies, contacts, deals (CRUD, search, filter, sort, pagination), default pipeline per
  organization, Kanban board with stage moves.
* **Projects and tasks:** projects (status, client, owner, dates, budget) and tasks (status, priority, assignee, due
  date; completion time stamped by the server). Project list with progress, a four-column task board with drag-and-drop,
  `/api/projects` and `/api/tasks` (list filters, CRUD, `PATCH /api/tasks/{id}/status`), example data, dashboard counts and
  overdue / due-soon signals. Written, **not compiled**. SQL (migration V4, dashboard queries) was run on PostgreSQL 16;
  the UI was driven in Chromium against the mock API (21 checks pass). `ProjectFlowIT` (9 tests) has never run.
* **Finance:** invoices with line items (auto-numbered `INV-0001` per organization; total always computed from the
  items, never stored; `overdue` computed from status and due date), status workflow DRAFT → SENT → PAID / VOID with
  server-enforced transitions (`PATCH /api/invoices/{id}/status`), only drafts editable, only drafts/voided deletable;
  expenses with categories; `GET /api/finance/summary` (outstanding, overdue, received/spent/net this month, 6-month
  series); an `overdue-invoices` dashboard signal; example invoices/expenses. Written, **not compiled**. Migration V5
  and the summary SQL were run on PostgreSQL 16; the UI (overview, invoices with a live-total line editor, expenses)
  was driven in Chromium against the mock API (31 checks pass). `FinanceFlowIT` (11 tests) has never run.
  Not built: payments/Stripe, PDF export, emailing invoices, tax, multiple currencies per invoice, recurring invoices.
  Invoice numbers are allocated as max+1 under a per-organization row lock, so simultaneous creates get consecutive
  numbers. "Today" and "this month" are UTC everywhere (application, database session and tests), so due dates roll
  over at midnight UTC (01:00 in Belgrade in winter); organization-specific time zones are not supported.
* **AI Workspace:** ask questions about your own data (projects, overdue invoices/tasks, open deals; capped,
  tenant-scoped, sanitised) through the Anthropic Messages API. The model can only **propose** tasks; each proposal
  is a row that does nothing until a person with MEMBER rights approves it (then the task is created through
  `TaskService` as that person) or rejects it. Decisions are atomic (`update … where status = 'PENDING'`), so two people
  cannot both approve one proposal; a proposal whose project was deleted meanwhile ends as FAILED with the reason.
  Token usage is stored per request and a per-organization monthly request limit applies. With no `ANTHROPIC_API_KEY`
  the page says it is not configured and the API answers 503: it never fabricates a reply. Requests and answers are
  visible to everyone in the organization (the UI says so). Written, **not compiled**; the UI was driven in Chromium
  against the mock API (21 checks pass).
  **Never run against the real Anthropic API** (no key or network here): the request/response shapes follow the
  documented Messages API with a forced tool call but are unverified live, and the default model id
  (`claude-sonnet-5-5`, override with `AI_MODEL`) may need adjusting. Prompt-injection note: record text is flattened
  and bracket-stripped, the system prompt marks it untrusted, and the model has no ability to act; the approval gate
  is the real defence. Not built: streaming, conversations/memory, other action types (only CREATE_TASK), per-user
  privacy of requests, token-based budgets or billing.
* **Executive dashboard:** KPIs, 6-month won revenue, pipeline by stage, attention signals, recent
  activity, all computed from real rows. Empty state when there is no data.
* **Example data:** admins can load/remove clearly marked fictional records (`demo = true`, shown with an
  "Example" badge and a banner).
* **Audit log** for sensitive actions (admin-only view).
* **Billing model:** plans and seat enforcement only (no payments).
* **Frontend:** design system (tokens, light/dark), auth pages, app shell with organization switcher,
  dashboard, companies, contacts, deals (board + list), settings (profile, password, organization,
  members, invitations, plan, activity); loading/empty/error/success states throughout.

## Security changes awaiting integration tests

* Refresh-token rotation is now atomic (`update ... where revoked_at is null`): of two concurrent refreshes with
  the same token exactly one succeeds.
* Passwords are validated in UTF-8 **bytes** (BCrypt reads only 72), via `PasswordPolicy`; oversize input can no
  longer cause a 500 or silent truncation. `PasswordPolicy` itself was compiled and run standalone (7 checks pass).
* Registration is throttled per client address (`app.throttle.register-attempts`, default 10 per window).
* Login is additionally limited per account (5x the per-client limit), so rotating IP addresses does not allow
  unlimited guessing, while a single attacker cannot trivially lock a victim out.
* OpenAPI/Swagger is **off** by default (on in the `dev` profile; opt in with `OPENAPI_ENABLED=true`).
* Dropped the unneeded `pgcrypto` extension (re-verified: all migrations apply on PostgreSQL 16 without it).
* New unit tests: `PasswordPolicyTest`, an extra `InMemoryLoginThrottleTest` case. App icon added.

Frontend hardening added later (verified in Chromium against the mock API, 8 checks):

* A `Content-Security-Policy` is sent on every page: same-origin only for everything, `object-src 'none'`,
  `frame-ancestors 'none'`, `form-action 'self'`. **Caveat:** `script-src` still contains `'unsafe-inline'` (Next.js
  inline bootstrap scripts) until a per-request nonce is added, so the CSP limits where scripts can load from but does
  not by itself stop injected inline script. `'unsafe-eval'` is only allowed in the dev server.
* The invitation token is removed from the address bar right after the page reads it (kept in memory), so it does not
  linger in history or screenshots. It was already hashed at rest and single-use.

Still open from the review: no email delivery (invitation and password-reset links are shared by hand), no nonce-based
CSP, and a tab that loses a simultaneous refresh race retries once, then signs out.

## Planned features

The following features are not implemented.

* Project Management extras: milestones, time tracking, dependencies (basic projects and tasks exist, see above)
* Finance extras: payments, PDF/email invoices, tax, multi-currency, recurring revenue, cash-flow forecasting
* AI Workspace extras: streaming, multi-turn conversations, more action types (drafting invoices, emails), budgets
* Automations extras: more triggers and actions (v1 has exactly one: overdue invoice → follow-up task), a rule editor for conditions, notifications; and third-party integrations
* **Payments:** Stripe (or similar), plan changes, invoices for the SaaS itself
* **Email delivery** (invitation and password-reset links are generated for an admin to share manually; nothing is emailed)
* Editable pipeline stages, bulk import/export, per-record comments and attachments
* PostgreSQL row-level security as a second tenant-isolation layer
* Strict Content-Security-Policy, password breach/strength checks, MFA
* The security review, load/performance testing and production-hardening phase
* End-to-end browser tests (Playwright) and visual regression

## Known limitations and open decisions

* **Password reset** is admin-issued: an admin creates a single-use link (valid 2 hours, only its hash is stored) and hands it to the person. It is refused for yourself, for equal or higher roles, and for anyone who belongs to another organization too (otherwise an admin of one organization could take over a person's access to another; those people must change their own password). Using the link revokes every refresh token, so other sessions end when their access token expires (at most 15 minutes); access tokens already issued are not revoked. A person who has forgotten their password and has no admin has no self-service path until email delivery exists. Never compiled or run against Spring.

* **Automations v1:** one trigger (a SENT invoice past its due date by N days) and one action (create a task in a chosen project). Each (rule, invoice) pair fires at most once, enforced by a unique claim row; the claim and the task are written in one transaction. The scheduler runs hourly (`app.automations.scheduler-enabled`, `AUTOMATIONS_SCHEDULER_ENABLED`), is off in tests, and uses no distributed lock because the claim makes overlapping runs harmless. Rules are ADMIN-only to change or run. If a rule's project is deleted the rule is paused, not deleted. Each run handles at most 50 invoices per rule; the rest follow on the next run. Created tasks have the rule's creator as `created_by` and no assignee. None of this has run against the real Spring stack.

* Access tokens live in memory only; a page reload restores the session from the HttpOnly refresh cookie.
* The in-memory login throttle is per instance; use `THROTTLE_MODE=redis` for multiple instances.
* Dashboard figures use the organization's single currency; no multi-currency conversion.
* No rate limiting on endpoints other than login.
* The AI monthly limit also counts requests still waiting for the model, but that count is kept in memory: it is
  exact for one backend instance (what Docker Compose runs); several instances could overshoot slightly.
