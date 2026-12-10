# Security

White Cat OS is a development-stage business workspace, not a production-approved customer-data system. Use synthetic organizations and records for demonstrations.

## Reporting a vulnerability

Please use GitHub's private vulnerability reporting if available. Otherwise contact the maintainer privately through the contact details on the GitHub profile. Provide the affected revision, a description and a minimal reproduction using synthetic data. Do not share credentials or customer records in public issues.

## Dependency checks

The migration to Spring Boot 4.1.3 and the accompanying dependency patches passed [OSV scanning](https://github.com/stefankabasaj/White-Cat/actions/runs/48451810859) and [CI](https://github.com/stefankabasaj/White-Cat/actions/runs/48451810765) at revision `63f81e3`. The scanner reported no issues in the manifests it analyzed. This is a point-in-time dependency check, not a penetration test or a production security certification.

No advisories are suppressed. Container publication requires passing CI and OSV checks. See [development status](docs/STATUS.md) and [deployment checklist](docs/DEPLOYMENT.md) before making a workspace public.
