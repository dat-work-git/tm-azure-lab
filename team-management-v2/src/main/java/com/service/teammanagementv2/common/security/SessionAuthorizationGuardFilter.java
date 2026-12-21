package com.service.teammanagementv2.common.security;

import com.service.teammanagementv2.common.api.DataResponseFactory;
import com.service.teammanagementv2.common.exception.BusinessException;
import com.service.teammanagementv2.common.exception.ErrorCode;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;

/**
 * Enforces session revocation after Spring Security
 * restores the principal from the Redis-backed session.
 */
public class SessionAuthorizationGuardFilter extends OncePerRequestFilter {

    private final CurrentUserProvider currentUserProvider;
    private final SessionRevocationService sessionRevocationService;
    private final DataResponseFactory responseFactory;
    private final ObjectMapper objectMapper;

    public SessionAuthorizationGuardFilter(
            CurrentUserProvider currentUserProvider,
            SessionRevocationService sessionRevocationService,
            DataResponseFactory responseFactory,
            ObjectMapper objectMapper
    ) {
        this.currentUserProvider = currentUserProvider;
        this.sessionRevocationService = sessionRevocationService;
        this.responseFactory = responseFactory;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        if (isPublicAuthenticationRequest(request)) {
            filterChain.doFilter(request, response);
            return;
        }

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof CurrentUser)) {
            filterChain.doFilter(request, response);
            return;
        }

        try {
            HttpSession session = request.getSession(false);
            if (session != null && sessionRevocationService.isRevoked(session.getId())) {
                throw new BusinessException(ErrorCode.AUTH_SESSION_EXPIRED);
            }
            currentUserProvider.getRequiredUser();
            filterChain.doFilter(request, response);
        } catch (BusinessException exception) {
            ErrorCode errorCode = exception.getErrorCode();
            if (errorCode == ErrorCode.AUTH_SESSION_EXPIRED || errorCode == ErrorCode.AUTH_UNAUTHORIZED) {
                SecurityContextHolder.clearContext();
                invalidateSession(request);
            }
            response.setStatus(errorCode.getHttpStatus().value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            objectMapper.writeValue(response.getOutputStream(), responseFactory.error(errorCode, null, request));
        }
    }

    private boolean isPublicAuthenticationRequest(HttpServletRequest request) {
        String path = request.getRequestURI();
        return ("GET".equalsIgnoreCase(request.getMethod()) && path.equals("/service/auth/csrf"))
                || ("POST".equalsIgnoreCase(request.getMethod()) && path.equals("/service/auth/login"));
    }

    private void invalidateSession(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
    }
}
