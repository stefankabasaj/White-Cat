package com.whitecat.os.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class JwtAuthenticationFilterTest {
    private final JwtService jwt = mock(JwtService.class);
    private final PrincipalResolver resolver = mock(PrincipalResolver.class);
    private final JwtAuthenticationFilter filter = new JwtAuthenticationFilter(jwt, resolver, new ObjectMapper());

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void databaseOutageStopsProtectedRequestWithoutLeakingDetails() throws Exception {
        UUID user = UUID.randomUUID(), org = UUID.randomUUID(), version = UUID.randomUUID();
        when(jwt.parse("token")).thenReturn(Optional.of(new JwtService.ParsedToken(user, org, version)));
        when(resolver.resolve(user, org, version)).thenThrow(new DataAccessResourceFailureException("private database address"));
        var request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer token");
        var response = new MockHttpServletResponse();
        var chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(503);
        assertThat(response.getContentAsString()).contains("SERVICE_UNAVAILABLE").doesNotContain("private database address");
        assertThat(chain.getRequest()).isNull();
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void invalidTokenDoesNotInvokeDatabase() throws Exception {
        when(jwt.parse("invalid")).thenReturn(Optional.empty());
        var request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer invalid");
        var chain = new MockFilterChain();
        filter.doFilter(request, new MockHttpServletResponse(), chain);
        assertThat(chain.getRequest()).isSameAs(request);
        verifyNoInteractions(resolver);
    }
}
