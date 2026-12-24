# Security

White Cat OS is a development-stage business workspace, not a production-approved customer-data system. Use synthetic organizations and records for demonstrations.

## Reporting a vulnerability

Please use GitHub's private vulnerability reporting if available. Otherwise contact the maintainer privately through the contact details on the GitHub profile. Provide the affected revision, a description and a minimal reproduction using synthetic data. Do not share credentials or customer records in public issues.

## Dependency checks

The migration to Spring Boot 4.1.3 and the accompanying dependency patches passed [OSV scanning](https://github.com/stefankabasaj/White-Cat/actions/runs/48451810859) and [CI](https://github.com/stefankabasaj/White-Cat/actions/runs/48451810765) at revision `63f81e3`. The scanner reported no issues in the manifests it analyzed. This is a point-in-time dependency check, not a penetration test or a production security certification.

No advisories are suppressed. Container publication requires passing CI and OSV checks. See [development status](docs/STATUS.md) and [deployment checklist](docs/DEPLOYMENT.md) before making a workspace public.

## Release artifact integrity

CI records SHA-256 for the verified Java package. Smoke tests and release jobs verify the downloaded package before building an image. Release publication records the commit, registry image digest, tag and Java package checksum (where applicable) in a per-image JSON artifact. Deploy by immutable registry digest. Checksums detect accidental corruption or package substitution without the corresponding checksum; they do not independently authenticate a compromised CI runner or artifact producer. The frontend is rebuilt from the checked-out revision and is not covered by the Java package checksum. Image signing, attestations and runtime image scanning remain separate controls.
