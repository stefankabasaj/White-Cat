package com.whitecat.os.ai;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.whitecat.os.common.ApiException;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

class AiRequestQuotaTest {

    private final NamedParameterJdbcTemplate jdbc = mock(NamedParameterJdbcTemplate.class);
    private final AiRequestQuota quota = new AiRequestQuota(jdbc);

    @Test
    void disabledAllowanceDoesNotCreateAReservation() {
        assertThatThrownBy(() -> quota.reserve(UUID.randomUUID(), 0)).isInstanceOf(ApiException.class);
        verifyNoInteractions(jdbc);
    }

    @Test
    void aRejectedAtomicUpdateReportsAnExhaustedAllowance() {
        when(jdbc.update(anyString(), anyMap())).thenReturn(0);
        assertThatThrownBy(() -> quota.reserve(UUID.randomUUID(), 2)).isInstanceOf(ApiException.class);
    }
}
