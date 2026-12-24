# Deployment checklist

White Cat OS is not yet approved for production customer data. Deploy a staging environment first.

## Before exposing an instance

- Require a successful backend, frontend, Compose/browser and dependency-audit job for the exact revision.
- Investigate all reported advisories, including build-time dependencies; run a Java dependency vulnerability scan separately.
- Use a dedicated staging database, synthetic records and an isolated network. Do not use production data or enable a live AI provider until its privacy terms and costs are reviewed.
- Keep PostgreSQL, Redis and Spring Boot off the public network. Compose binds the frontend to loopback by default; use a TLS reverse proxy on the host.
- Generate a unique random JWT secret (for example, `openssl rand -base64 48`) and database password. Never commit the populated environment file or database backups. The ignore rules cover common local secret and dump filenames, but do not protect files already tracked by Git.
- Set `SPRING_PROFILES_ACTIVE=prod`, `COOKIE_SECURE=true`, `THROTTLE_MODE=redis`, `REDIS_HEALTH_ENABLED=true`, `OPENAPI_ENABLED=false`. Set both frontend URL and CORS origin to the actual HTTPS origin, without a trailing slash. Startup rejects insecure production settings.
- Confirm that the trusted reverse proxy controls forwarded headers and that the API is not directly reachable.
- Limit signup, login and request body rates at the reverse proxy. Configure logs, alerts, database resource limits, and an incident response procedure.

## Single-host staging

With Docker Compose installed, copy `.env.example` to `.env`, configure the values above and restrict file permissions (chmod 600). Build and start with:

```sh
docker compose up -d --build --wait
docker compose ps
curl --fail http://127.0.0.1:8080/actuator/health
```

Configure an HTTPS reverse proxy for the chosen DNS name. The frontend forwards API calls to the backend over the private Compose network. Do not publish database or backend ports to the internet. The actual hostname, TLS certificates and proxy must be configured on the deployment host.

## Backup and recovery

Use encrypted backups and off-host retention. A backup is not verified until a restore has been tested against a disposable database. Example local dump:

```sh
umask 077
docker compose exec -T postgres sh -c 'pg_dump -U "$POSTGRES_USER" -d "$POSTGRES_DB" -Fc' > whitecat-backup.dump
```

Review Flyway migrations and database capacity before upgrading. V10 adds credential versions to user and refresh-token records. Stop old API instances before applying V10; mixed-version session issuance is not supported. Previously issued access tokens must refresh or sign in again. V11 backfills AI monthly usage; stop old API instances before applying it so calls cannot bypass the shared counter. V12 closes existing reset links because their original credential versions cannot be established; issue fresh links after upgrading. V13 adds refresh-token families; old rows are assigned separate families and previous rotation chains cannot be reconstructed. Stop old API instances before applying the migration. Large existing tables may need a planned maintenance window for index creation. Keep the previous application image; do not assume database migrations can be rolled back automatically.

## Performance

The local load smoke test performs 120 authenticated reads across two populated synthetic tenants, using stages of 4, 12 and 4 concurrent workers. It checks tenant-scoped project IDs and dashboard counts during the burst and after it. CI uploads a JSON report with median, p95, maximum latency and throughput. It verifies basic behavior, not production throughput. Configure DB_POOL_MAX, DB_POOL_MIN and DB_POOL_TIMEOUT_MS per backend replica (defaults: 10, 2 and 5000 ms). Budget the combined pool size below the database connection limit and leave room for operational connections. Run larger benchmarks with representative tenant data, measure query plans (EXPLAIN ANALYZE), and set SLOs before sizing infrastructure. Monitor API latency, database connections, CPU/memory, error rates and backup freshness.

AI admission control defaults to four concurrent requests per backend instance (AI_MAX_CONCURRENT_REQUESTS). Saturated requests return HTTP 503 / AI_BUSY before reserving monthly quota or calling the provider; permits are released on success or failure. This is an instance-local bulkhead, not a cluster-wide concurrency limit. Total concurrency increases with the number of replicas. Monthly quota remains shared in PostgreSQL. Size the limit for provider quotas and available request threads.

The AI circuit opens after three consecutive upstream errors by default (AI_CIRCUIT_FAILURE_THRESHOLD). During the 30-second cooldown (AI_CIRCUIT_COOLDOWN), new work receives 503 / AI_PROVIDER_UNAVAILABLE before consuming monthly quota. After the cooldown one recovery probe is allowed. A failed probe reopens the circuit; a successful request closes it. Quota and authorization errors do not count as provider failures. The circuit is local to each instance and no billable provider requests are automatically retried.

V16 adds a PostgreSQL admission window per organization, shared across backend replicas (AI_REQUESTS_PER_MINUTE, default 12 per 60-second window). Rate rejection returns 429 / AI_RATE_LIMIT and rolls back the monthly quota increment. One row per organization is reused; this is a fixed window anchored to the first admitted request, not a sliding-window limit. Stop old API instances before upgrading so they cannot bypass the new admission check.

Authentication database outages fail closed with a structured HTTP 503 response, rather than being mistaken for an invalid session. Database resource and transaction acquisition failures in controllers also map to 503 without leaking infrastructure details. Clients should retry safe reads with backoff, not automatically repeat arbitrary mutations.

## Automated restore verification

CI stops application writers after creating representative synthetic records, takes a custom-format PostgreSQL dump, and restores into a newly created database on the disposable PostgreSQL instance. The check compares row counts and deterministic hashes of all application tables (including Flyway history), plus constraints and index definitions. It also detects source changes during verification. The temporary database and private dump files are removed; only a summary containing elapsed time and table count is uploaded. Never run the fixture verifier against production data. It deliberately uses whole-table aggregation suitable only for small fixtures.

For production, use encrypted off-host backups, access-controlled retention, monitored backup freshness, and recovery drills on an independent instance. Document and measure RPO and RTO, verify roles and grants separately, and exercise point-in-time recovery with WAL archiving if required. The CI check is not a production backup schedule or a full infrastructure recovery drill.

## Sustained read smoke

The local CI load script follows the short burst with a paced 30-second authenticated read workload using four workers, targeting at most 20 requests per second. It preserves the same response and tenant checks as the burst. ENDURANCE_SECONDS can be set from 15 to 300 for a disposable local stack. The JSON report records throughput, median/p95/max latency, request errors, and Docker CPU, memory and PID snapshots before and after the workload. A request error, replaced/restarted container or observed OOM fails the test. The resource snapshots are diagnostic, not a memory-leak detector or a production SLO. For capacity and leak analysis, use longer isolated workloads, heap/GC measurements, representative data and infrastructure monitoring. Never target a live production service with this fixture.

Restore verification now uses canonical PostgreSQL session formatting and independently compares each table, column, constraint and index. A mismatch fails the job and reports only affected object names, never row data or hashes. No equivalence check is skipped. The previous aggregate comparison failed without identifying the affected object; the root cause remains subject to the next CI result.

The object-level diagnostics isolated the remaining restore mismatch to CHECK constraints on varchar status and category columns. The verifier now reparses each CHECK definition on an empty temporary table of the same column types, compares the resulting definition and the original validation/inheritance flags, and still fails on missing or changed constraints. This tests the hypothesis that restore changes implicit cast representation, without ignoring enum checks. Full CI is required to confirm it.

A separate PostgreSQL recovery regression job exercises the production-independent fixture before release: varchar enumeration CHECKs, numeric and nullable checks, foreign keys, default values, a partial index and an unvalidated CHECK. It uses the same restore verifier as the full-stack smoke test. The fixture is intentionally small and isolated, without published ports or customer data. The release workflow still requires all reusable CI jobs, including both recovery checks.

## JVM memory and diagnostics

The local Compose Java services have explicit, configurable container memory ceilings so that JVM heap ergonomics do not size themselves against the entire host. The default heap budget is 65 percent of that ceiling, leaving headroom for threads, metaspace, JIT, direct buffers and native memory. The backend container limit is 1536m. These are starting budgets for local and CI fixtures, not measured production sizing. JVM ExitOnOutOfMemoryError terminates the process after a Java heap OOM instead of leaving a partially broken instance running; container-level OOM and native failures still require external monitoring and recovery policy.

Set JAVA_GC_LOGGING to a JVM unified logging option, e.g. -Xlog:gc*,safepoint:stdout:time,uptime,level,tags, to inspect garbage collection under an isolated load test. It defaults to empty. Review logs and the endurance report before adjusting JAVA_OPTS or memory limits. For deeper analysis, record JFR locally on synthetic data; do not publish heap dumps or recordings from customer workloads. These settings are not proof of lower latency or absence of memory leaks.

## Performance quality gate

The full-stack CI now enforces initial absolute budgets: all 120 burst reads must pass, burst p95 <= 750 ms, sustained p95 <= 250 ms, at least 15 successful reads/second over the configured 15–300 second test, zero request errors, stable containers, and a successful restore report. These intentionally generous thresholds catch severe regressions on shared runners; they are not production SLOs or relative baseline comparisons. The release workflow depends on the same CI. A JSON gate report records failed checks without request data. Tighten budgets only after collecting repeated measurements and use representative production-like workloads for capacity planning.

## Request correlation

White Cat generates a fresh server-owned X-Request-Id for each backend request, ignoring caller-provided identifiers. The ID is returned in the response header and supported RFC 7807 error responses, and is available in the request's logging context. CORS exposes the header to permitted origins. This enables support to correlate a failure with backend logs without logging request bodies or tokens. It is not full distributed tracing, and IDs are not propagated through asynchronous jobs or external AI calls. Preserve the header through trusted reverse proxies.
