package com.whitecat.os.common;

import jakarta.servlet.ServletException;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RequestIdFilterTest {
    private final RequestIdFilter filter = new RequestIdFilter();

    @AfterEach
    void cleanup() {
        MDC.clear();
    }

    @Test
    void generatesServerIdAndIgnoresClientValue() throws Exception {
        var request = new MockHttpServletRequest();
        request.addHeader(RequestIdFilter.HEADER, "untrusted");
        var response = new MockHttpServletResponse();
        filter.doFilter(request, response, (req, res) -> {
            String id = RequestIdFilter.currentId();
            assertThat(UUID.fromString(id).toString()).isEqualTo(id);
            assertThat(response.getHeader(RequestIdFilter.HEADER)).isEqualTo(id).isNotEqualTo("untrusted");
        });
        assertThat(RequestIdFilter.currentId()).isNull();
    }

    @Test
    void restoresThreadContextEvenWhenRequestThrows() {
        MDC.put(RequestIdFilter.MDC_KEY, "outer");
        assertThatThrownBy(() -> filter.doFilter(new MockHttpServletRequest(),
                new MockHttpServletResponse(), (req, res) -> {
                    throw new ServletException("test failure");
                })).isInstanceOf(ServletException.class);
        assertThat(RequestIdFilter.currentId()).isEqualTo("outer");
    }
}
