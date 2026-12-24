# Development status

White Cat OS is a development-stage business management application. Passing automated checks establishes a tested baseline, not production readiness.

## Verification

The [CI run at `7693296`](https://github.com/stefankabasaj/White-Cat/actions/runs/48817849301) passed on December 11, 2026. All four jobs completed successfully: backend, frontend, dependency audit and Docker. The checks covered:

| Area | Evidence |
|---|---|
| Backend | 44 unit tests and 92 integration tests, with PostgreSQL 16, Flyway migrations and Hibernate validation. |
| Frontend | Type checking, lint, 44 tests and production build. |
| Docker | Container build, startup, registration and dashboard API smoke checks. |
| Browser | Chromium registration, company lifecycle, session restore, mobile navigation and sign-in/out against the Compose API. |
| Load smoke | Concurrent local API smoke test passed. Small synthetic CI workload, not a capacity benchmark. |
| Dependencies | The runtime dependency audit job passed. The earlier OSV migration scan reported no issues; see SECURITY.md for its revision. |
| AI provider | Controlled inputs exercise parsing and application flows; live provider behavior is not verified. |

These results apply to the named revision only. See [current workflow runs](https://github.com/stefankabasaj/White-Cat/actions) for subsequent changes. Broader browser coverage and visual regression remain outstanding. The backend job publishes JaCoCo and test reports; OSV runs on dependency changes and on a weekly schedule.

## Implemented scope

- Organization registration, login, access tokens, rotating refresh cookies, membership and role management.
- Invitations and admin-issued password reset links, seat limits and audit history.
- CRM companies, contacts and deals, with a sales pipeline.
- Project and task management, including progress and due dates.
- Invoice line items, status transitions, expenses and monthly finance summaries.
- Dashboard metrics and optional sample data.
- AI questions and task proposals, with an approval step before task creation.
- Automated follow-up tasks for overdue invoices.

## Security and consistency

Tenant-specific queries and composite foreign keys are the primary organization isolation controls. They do not replace database row-level security. Role and membership checks occur on authenticated requests. Password reset redemption rechecks the issuer's permissions and the target's current memberships. Membership operations use an organization lock; invitation consumption is conditional on a pending, unexpired token. Invoice mutations acquire a row lock before checking status. The frontend rejects responses from a previous workspace, avoids retries after workspace changes and clears cached queries when the active account, organization or role changes. API requests and cookie refresh reject redirects.

Refresh credentials are hashed at rest and delivered in an HttpOnly cookie. Passwords use BCrypt; credential limits are measured in UTF-8 bytes. Redis is available for shared login throttling. AI suggestions are not executed without approval.

## Known limitations

- Invitation and password reset links are shared manually. Self-service password recovery and email delivery are not implemented.
- Credential versions invalidate access and refresh tokens after a password change or reset commits. Access tokens issued before V10 must refresh or sign in again. Reset links issued under an earlier credential version cannot change the current password. V12 invalidates open legacy links at upgrade; its [full CI](https://github.com/stefankabasaj/White-Cat/actions/runs/48569382583) passed. The full CI at `4691c7e` passed after updating the tenant-isolation test for credential versioning. V13 groups refresh tokens by session family and serializes refresh/logout using the user row lock. The backend suite passed in the CI run at `7693296`. Logout revokes the refresh family, not already-issued access tokens; organization switching without a cookie retains its bearer-only behavior. Historical rotation chains cannot be reconstructed during V13 backfill. Password-reset issuance and redemption are serialized with membership changes in the issuing organization, not across all organizations.
- A login throttle is not a comprehensive rate limiter. AI request allowances now use an atomic PostgreSQL counter per organization and UTC month. Failed or interrupted provider calls consume a reservation; this is a request count, not a billing or token-cost cap. V11 is covered by the PostgreSQL integration suite in the CI run above. AI provider calls already in progress cannot be recalled, but saving and returning their results requires the caller to retain write permission and the same credential version. The check is serialized with membership changes in the organization. Other requests already in progress can still complete after a membership or role change.
- The AI workspace sends selected organization data and user prompts to the configured provider. History is shared within the organization. Verify provider configuration, privacy terms and retention before production use.
- Dates and summary periods use UTC on the server. The organization has one display currency; changing it does not convert previously recorded values. There is no multi-currency accounting.
- V15 initializes a durable per-organization invoice counter from existing invoice numbers. Allocation is serialized under an organization lock, and subsequent deletions do not release numbers for reuse. Previously deleted numbers cannot be recovered from the invoice table; this is not a regulatory invoicing sequence.
- Automation rules support one trigger and action. Each rule/invoice pair is claimed once, with a batch limit of 50 invoices per rule. Rule and invoice eligibility is rechecked under row locks before each task is created. Further concurrency and capacity testing is still needed.
- CSP allows inline scripts for framework compatibility. Nonce-based CSP, MFA, database row-level security, representative load testing, verified backups and operational monitoring remain outstanding. CI includes an npm advisory gate and a bounded local load smoke test. After migrating to Spring Boot 4.1.3, the [OSV scan](https://github.com/stefankabasaj/White-Cat/actions/runs/48451810859) reported no issues at revision `63f81e3`. The [CI run](https://github.com/stefankabasaj/White-Cat/actions/runs/48451810765) passed 44 unit tests, 84 integration tests, frontend checks and Docker/browser smoke tests. These are revision-specific results, not a production security assessment. Container releases require successful tests and a passing OSV scan.

## Planned work

Payment processing, invoice PDF/email export, tax and recurring invoicing, configurable pipelines, import/export, attachments, milestones, time tracking, additional automation triggers and AI action types are not implemented.

Run the CI checks before deployment. Complete browser coverage, live provider verification, security review and production operational checks before handling customer data. See [deployment checklist](DEPLOYMENT.md).

Dashboard reporting consolidates related counts and signals into five SQL statements per summary, preserving tenant filters and a repeatable-read snapshot. The reduction in round trips is structural; production latency has not been benchmarked.
