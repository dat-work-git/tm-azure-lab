package com.service.teammanagementv2.common.security;

import com.service.teammanagementv2.common.api.DataResponseFactory;
import com.service.teammanagementv2.common.exception.ErrorCode;
import com.service.teammanagementv2.config.SessionLifetimeProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.MediaType;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.Authentication;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.time.Clock;
import java.time.Instant;

public class SessionAbsoluteLifetimeFilter extends OncePerRequestFilter {

    public static final String AUTHENTICATED_AT_ATTRIBUTE =
            SessionAbsoluteLifetimeFilter.class.getName() + ".authenticatedAt";

    private final SessionLifetimeProperties properties;
    private final DataResponseFactory responseFactory;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public SessionAbsoluteLifetimeFilter(
            SessionLifetimeProperties properties,
            DataResponseFactory responseFactory,
            ObjectMapper objectMapper,
            Clock clock
    ) {
        this.properties = properties;
        this.responseFactory = responseFactory;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        HttpSession session = request.getSession(false);
        Instant authenticatedAt = session == null ? null : authenticatedAt(session);
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        boolean authenticatedSession = authentication != null && authentication.isAuthenticated()
                && authentication.getPrincipal() instanceof CurrentUser;
        if (authenticatedSession && session != null && authenticatedAt == null) {
            // Sessions created before this filter was deployed still receive a real
            // absolute deadline instead of bypassing the lifetime check forever.
            authenticatedAt = Instant.ofEpochMilli(session.getCreationTime());
            session.setAttribute(AUTHENTICATED_AT_ATTRIBUTE, authenticatedAt);
        }
        if (!authenticatedSession || (authenticatedAt != null && !isExpired(authenticatedAt))) {
            filterChain.doFilter(request, response);
            return;
        }

        session.invalidate();
        SecurityContextHolder.clearContext();
        response.setStatus(ErrorCode.AUTH_SESSION_EXPIRED.getHttpStatus().value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        objectMapper.writeValue(
                response.getOutputStream(),
                responseFactory.error(ErrorCode.AUTH_SESSION_EXPIRED, null, request)
        );
    }

    boolean isExpired(long creationTimeMillis) {
        return isExpired(Instant.ofEpochMilli(creationTimeMillis));
    }

    boolean isExpired(Instant authenticatedAt) {
        Instant expiresAt = authenticatedAt.plus(properties.getAbsoluteLifetime());
        return !Instant.now(clock).isBefore(expiresAt);
    }

    private Instant authenticatedAt(HttpSession session) {
        Object value = session.getAttribute(AUTHENTICATED_AT_ATTRIBUTE);
        if (value instanceof Instant instant) {
            return instant;
        }
        if (value instanceof java.util.Date date) {
            return date.toInstant();
        }
        if (value instanceof Number number) {
            return Instant.ofEpochMilli(number.longValue());
        }
        return null;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/service/");
    }
}
