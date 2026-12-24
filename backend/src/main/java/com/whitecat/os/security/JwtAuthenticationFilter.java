package com.whitecat.os.security;

import com.whitecat.os.common.CurrentUser;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.http.HttpStatus;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.web.filter.OncePerRequestFilter;

/** Resolves a bearer token to a current organization member. */
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtService jwtService;
    private final PrincipalResolver principalResolver;
    private final ObjectMapper objectMapper;

    public JwtAuthenticationFilter(JwtService jwtService, PrincipalResolver principalResolver, ObjectMapper objectMapper) {
        this.jwtService = jwtService;
        this.principalResolver = principalResolver;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null && header.startsWith(BEARER_PREFIX)
                && SecurityContextHolder.getContext().getAuthentication() == null) {
            String token = header.substring(BEARER_PREFIX.length()).trim();
            try {
                jwtService.parse(token)
                        .flatMap(claims -> principalResolver.resolve(
                                claims.userId(), claims.organizationId(), claims.credentialVersion()))
                        .ifPresent(user -> authenticate(request, user));
            } catch (DataAccessResourceFailureException | CannotCreateTransactionException ex) {
                SecurityContextHolder.clearContext();
                SecurityConfig.writeProblem(objectMapper, response, HttpStatus.SERVICE_UNAVAILABLE,
                        "SERVICE_UNAVAILABLE", "Authentication is temporarily unavailable");
                return;
            }
        }
        chain.doFilter(request, response);
    }

    private void authenticate(HttpServletRequest request, CurrentUser user) {
        UsernamePasswordAuthenticationToken authentication =
                new UsernamePasswordAuthenticationToken(user, null, user.role().authorities());
        authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
        SecurityContextHolder.getContext().setAuthentication(authentication);
    }
}
