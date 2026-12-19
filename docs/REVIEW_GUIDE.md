# Reviewing White Cat OS

White Cat OS models the work of an agency: managing client relationships, delivering projects and collecting invoices. This guide focuses on the backend decisions rather than the number of features.

## Walk through the application

Start the local Compose stack using the [README](../README.md#getting-started). Create an organization, add a company and a deal, create a project with a task, then create an invoice for a client. The AI workspace is optional and requires provider configuration.

## Engineering review

| Question | Where to start | Design trade-off |
| --- | --- | --- |
| How does the API know which organization a request belongs to? | [MembershipPrincipalResolver](../backend/src/main/java/com/whitecat/os/auth/MembershipPrincipalResolver.java), [database model](DATABASE.md) | Current membership is checked against the database; tenant-scoped queries and composite foreign keys constrain access. PostgreSQL row-level security is not implemented. |
| How are concurrent invoice updates handled? | [InvoiceService](../backend/src/main/java/com/whitecat/os/finance/InvoiceService.java) | Row locks serialize mutations. Clients do not supply optimistic version checks. |
| How does an overdue invoice become a task without repeated follow-ups? | [AutomationService](../backend/src/main/java/com/whitecat/os/automation/AutomationService.java) | A unique rule/invoice claim and locked eligibility checks prevent duplicate tasks for the same pair. Broader load testing is outstanding. |
| Can the AI workspace change business data without approval? | [AI approval sequence](ARCHITECTURE.md#tenant-boundary-and-ai-approval) | Proposed tasks require approval and authorization. Provider privacy and live integration checks remain outstanding. |

## Review the test evidence

The [development status](STATUS.md) records the revision-specific verification results and known limitations. Start there, then open [GitHub Actions](https://github.com/stefankabasaj/White-Cat/actions) for the revision under review.

The backend uses PostgreSQL integration tests in addition to unit tests. The frontend has automated tests and build checks; CI also includes Compose and browser smoke checks. See the [README](../README.md#tests) for local commands.

## Deployment boundary

This is a development-stage application, not a verified production service. There is no documented public hosted demo. Container publishing does not establish production readiness. Follow the [deployment checklist](DEPLOYMENT.md) before handling customer data.
