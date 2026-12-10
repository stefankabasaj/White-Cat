# Development status

White Cat OS is a development-stage business management application. Passing automated checks establishes a tested baseline, not production readiness.

## Verification

| Area | Evidence |
|---|---|
| Backend | Maven compilation, unit tests and integration tests against PostgreSQL 16 via Testcontainers passed in CI at `ff60937`. |
| Frontend | Type checking, linting, unit/component tests and production build passed at `ff60937`. |
| Docker | Image build passed at `ff60937`; a later documentation-only revision encountered Maven Central HTTP 429 during the Docker build. |
| Database | Flyway migrations and Hibernate schema validation are exercised by backend integration tests. Earlier isolated SQL checks also tested tenant foreign keys and constraints. |
| Browser | Earlier browser checks used a mock API. A real Chromium smoke test against the Compose stack has been added to CI; its first successful execution must be confirmed. Broader browser and visual regression coverage remains outstanding. |
| AI provider | The response parser and application flows are tested with controlled inputs. Live Anthropic API behavior and model availability have not been verified. |

The CI workflow now uses the Maven installation on the hosted runner to avoid a separate Maven distribution download. At revision `d6f9bfd`, the [full CI run](https://github.com/stefankabasaj/White-Cat/actions/runs/48377137638) passed, including Compose startup and API smoke checks. New revisions must be checked separately.

At revision `6642540`, the [full CI run](https://github.com/stefankabasaj/White-Cat/actions/runs/48427569788) passed after adding concurrency tests for CRM and task transitions, automation candidate revalidation and session handling.

See [successful CI run](https://github.com/stefankabasaj/White-Cat/actions/runs/48349031933) and [current workflow runs](https://github.com/stefankabasaj/White-Cat/actions). Later revisions require their own CI results. The workflow now includes Compose startup and a registration/dashboard smoke check.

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

Tenant-specific queries and composite foreign keys enforce organization boundaries. Role and membership checks occur on authenticated requests. Password reset redemption rechecks the issuer's permissions and the target's current memberships. Membership operations use an organization lock; invitation consumption is conditional on a pending, unexpired token. Invoice mutations acquire a row lock before checking status. The frontend rejects stale cross-workspace requests and clears caches when the active account or organization changes.

Refresh credentials are hashed at rest and delivered in an HttpOnly cookie. Passwords use BCrypt; credential limits are measured in UTF-8 bytes. Redis is available for shared login throttling. AI suggestions are not executed without approval.

## Known limitations

- Invitation and password reset links are shared manually. Self-service password recovery and email delivery are not implemented.
- Existing access tokens expire naturally after password reset; they are not immediately revoked. Revocation and cross-tab behavior still warrant concurrency testing.
- A login throttle is not a comprehensive rate limiter. Distributed AI request quotas are not implemented.
- The AI workspace sends selected organization data and user prompts to the configured provider. History is shared within the organization. Verify provider configuration, privacy terms and retention before production use.
- Dates and summary periods use UTC on the server. The organization has one display currency; changing it does not convert previously recorded values. There is no multi-currency accounting.
- Invoice numbers are allocated from the highest existing number under an organization lock; this is not a regulatory invoicing sequence.
- Automation rules support one trigger and action. Each rule/invoice pair is claimed once, with a batch limit of 50 invoices per rule. Rule and invoice eligibility is rechecked under row locks before each task is created. Further concurrency and capacity testing is still needed.
- CSP allows inline scripts for framework compatibility. Nonce-based CSP, MFA, database row-level security, Java dependency auditing, representative load testing, verified backups and operational monitoring remain outstanding. CI includes an npm advisory gate and a bounded local load smoke test; results must be checked for each revision.

## Planned work

Payment processing, invoice PDF/email export, tax and recurring invoicing, configurable pipelines, import/export, attachments, milestones, time tracking, additional automation triggers and AI action types are not implemented.

Run the CI checks before deployment. Complete browser coverage, live provider verification, security review and production operational checks before handling customer data. See [deployment checklist](DEPLOYMENT.md).
