package com.whitecat.os.ai;

import com.whitecat.os.common.ApiException;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Counts admitted AI requests in PostgreSQL, shared by all API instances. */
@Service
public class AiRequestQuota {

    private static final String MONTH = "date_trunc('month', current_timestamp at time zone 'UTC')::date";

    private final NamedParameterJdbcTemplate jdbc;

    public AiRequestQuota(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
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
