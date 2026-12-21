package com.service.teammanagementv2.common.security;

import com.service.teammanagementv2.common.api.DataResponseFactory;
import com.service.teammanagementv2.common.exception.ErrorCode;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.RedisSystemException;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;

/**
 * Redis is the source of truth for the authenticated session. If the session
 * repository cannot reach Redis, fail closed with a stable API envelope instead
 * of turning the incident into a misleading 401 or an HTML 500 response.
 */
public class SessionStoreFailureFilter extends OncePerRequestFilter {

    private final DataResponseFactory responseFactory;
    private final ObjectMapper objectMapper;

    public SessionStoreFailureFilter(DataResponseFactory responseFactory, ObjectMapper objectMapper) {
        this.responseFactory = responseFactory;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        try {
            filterChain.doFilter(request, response);
        } catch (RedisConnectionFailureException | RedisSystemException exception) {
            if (response.isCommitted()) {
                throw exception;
            }
            response.resetBuffer();
            response.setStatus(ErrorCode.SESSION_STORE_UNAVAILABLE.getHttpStatus().value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setHeader("Cache-Control", "no-store");
            objectMapper.writeValue(response.getOutputStream(),
                    responseFactory.error(ErrorCode.SESSION_STORE_UNAVAILABLE, null, request));
        }
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/service/");
    }
}
