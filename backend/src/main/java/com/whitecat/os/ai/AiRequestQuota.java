package com.whitecat.os.ai;

import com.whitecat.os.common.ApiException;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Counts admitted AI requests in PostgreSQL, shared by all API instances. */
@Service
public class AiRequestQuota {

    private static final String MONTH = "date_trunc('month', current_timestamp at time zone 'UTC')::date";

    private final NamedParameterJdbcTemplate jdbc;
    private final int perMinuteLimit;

    @Autowired
    public AiRequestQuota(NamedParameterJdbcTemplate jdbc,
                          @Value("${app.ai.requests-per-minute:12}") int perMinuteLimit) {
        if (perMinuteLimit < 1) {
            throw new IllegalArgumentException("AI requests per minute must be positive");
        }
        this.jdbc = jdbc;
        this.perMinuteLimit = perMinuteLimit;
    }

    /** A committed reservation is never refunded, even if the provider call fails. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void reserve(UUID organizationId, int limit) {
        if (limit <= 0) {
            throw exhausted(limit);
        }
        int admitted = jdbc.update("""
                insert into ai_monthly_usage (organization_id, month_start, requests)
                values (:org, %s, 1)
                on conflict (organization_id, month_start) do update
                    set requests = ai_monthly_usage.requests + 1
                    where ai_monthly_usage.requests < :limit
                """.formatted(MONTH), Map.of("org", organizationId, "limit", limit));
        if (admitted != 1) {
            throw exhausted(limit);
        }

        // Monthly usage and short-window admission commit together. A rate rejection
        // rolls back the monthly increment, so it never consumes provider allowance.
        int allowed = jdbc.update("""
                insert into ai_admission_rate (organization_id, window_start, requests)
                values (:org, statement_timestamp(), 1)
                on conflict (organization_id) do update
                set window_start = case
                        when ai_admission_rate.window_start <= statement_timestamp() - interval '60 seconds'
                        then statement_timestamp() else ai_admission_rate.window_start end,
                    requests = case
                        when ai_admission_rate.window_start <= statement_timestamp() - interval '60 seconds'
                        then 1 else ai_admission_rate.requests + 1 end
                where ai_admission_rate.window_start <= statement_timestamp() - interval '60 seconds'
                   or ai_admission_rate.requests < :rate
                """, Map.of("org", organizationId, "rate", perMinuteLimit));
        if (allowed != 1) {
            throw new ApiException(org.springframework.http.HttpStatus.TOO_MANY_REQUESTS, "AI_RATE_LIMIT",
                    "Too many AI requests for this organization. Please try again shortly.");
        }
    }

    @Transactional(readOnly = true)
    public long usedThisMonth(UUID organizationId) {
        Long count = jdbc.queryForObject("""
                select coalesce((select requests from ai_monthly_usage
                    where organization_id = :org and month_start = %s), 0)
                """.formatted(MONTH), Map.of("org", organizationId), Long.class);
        return count == null ? 0 : count;
    }

    private static ApiException exhausted(int limit) {
        return ApiException.tooManyRequests("This organization has used its "
                + limit + " AI requests for this month");
    }
}
