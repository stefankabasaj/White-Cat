# Security

White Cat OS is a development-stage business workspace, not a production-approved customer-data system. Use synthetic organizations and records for demonstrations.

## Reporting a vulnerability

Please use GitHub's private vulnerability reporting if available. Otherwise contact the maintainer privately through the contact details on the GitHub profile. Provide the affected revision, a description and a minimal reproduction using synthetic data. Do not share credentials or customer records in public issues.

## Current dependency status

The [OSV scan](https://github.com/stefankabasaj/White-Cat/actions/runs/48442585104) after the Java dependency patches reported seven advisories, including four in two frontend development dependencies. The lockfile has since been updated for those two dependencies; check the latest CI and OSV results to verify remediation.

Three remaining Spring Framework advisories in that scan concern specific rendering and error-handling use cases:

- [CVE-2026-47884](https://spring.io/security/cve-2026-47884/)
- [CVE-2026-47890](https://spring.io/security/cve-2026-47890/)
- [CVE-2026-59281](https://github.com/advisories/GHSA-549f-4rpc-3rw9)

Spring lists 6.2.20 as an enterprise-support fix and 7.0.9 as an open-source fix. Moving to the open-source fix requires migrating the Spring Boot stack together rather than mixing incompatible Spring module versions. The reviewed REST error handler returns structured problem details, but the affected features have not undergone a complete reachability assessment.

No advisory is suppressed, and publishing container images requires passing CI and OSV checks. See [development status](docs/STATUS.md) and [deployment checklist](docs/DEPLOYMENT.md) before making a workspace public.
