package com.service.teammanagementv2.auth.controller;

import com.service.teammanagementv2.auth.dto.CsrfReadyResponse;
import com.service.teammanagementv2.auth.dto.LoginRequest;
import com.service.teammanagementv2.auth.dto.LoginResponse;
import com.service.teammanagementv2.auth.dto.LogoutResponse;
import com.service.teammanagementv2.auth.dto.MeResponse;
import com.service.teammanagementv2.auth.service.AuthService;
import com.service.teammanagementv2.notification.service.NotificationService;
import com.service.teammanagementv2.common.exception.BusinessException;
import com.service.teammanagementv2.common.exception.ErrorCode;
import com.service.teammanagementv2.common.security.CurrentUser;
import com.service.teammanagementv2.common.security.CurrentUserProvider;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.dao.DataAccessException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/service/auth")
public class AuthController {

    private final AuthService authService;
    private final CurrentUserProvider currentUserProvider;
    private final SecurityContextRepository securityContextRepository;
    private final SessionAuthenticationStrategy sessionAuthenticationStrategy;
    private final CsrfTokenRepository csrfTokenRepository;
    private final NotificationService notificationService;

    public AuthController(
            AuthService authService,
            CurrentUserProvider currentUserProvider,
            SecurityContextRepository securityContextRepository,
            SessionAuthenticationStrategy sessionAuthenticationStrategy,
            CsrfTokenRepository csrfTokenRepository,
            NotificationService notificationService
    ) {
        this.authService = authService;
        this.currentUserProvider = currentUserProvider;
        this.securityContextRepository = securityContextRepository;
        this.sessionAuthenticationStrategy = sessionAuthenticationStrategy;
        this.csrfTokenRepository = csrfTokenRepository;
        this.notificationService = notificationService;
    }

    @GetMapping("/csrf")
    public CsrfReadyResponse csrf(HttpServletRequest request) {
        CsrfToken csrfToken = (CsrfToken) request.getAttribute(CsrfToken.class.getName());
        if (csrfToken != null) {
            csrfToken.getToken();
        }
        return new CsrfReadyResponse();
    }

    @PostMapping("/login")
    public LoginResponse login(
            @Valid @org.springframework.web.bind.annotation.RequestBody LoginRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse
    ) {
        Authentication authentication = authService.authenticate(request, httpRequest.getRemoteAddr());
        try {
            sessionAuthenticationStrategy.onAuthentication(authentication, httpRequest, httpResponse);
        } catch (org.springframework.security.web.authentication.session.SessionAuthenticationException exception) {
            SecurityContextHolder.clearContext();
            throw new BusinessException(ErrorCode.SESSION_STORE_UNAVAILABLE);
        }
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        java.time.Instant authenticatedAt = java.time.Instant.now();
        HttpSession session = httpRequest.getSession(true);
        session.setAttribute(
                com.service.teammanagementv2.common.security.SessionAbsoluteLifetimeFilter.AUTHENTICATED_AT_ATTRIBUTE,
                authenticatedAt
        );
        try {
            securityContextRepository.saveContext(context, httpRequest, httpResponse);
        } catch (DataAccessException exception) {
            SecurityContextHolder.clearContext();
            throw new BusinessException(ErrorCode.SESSION_STORE_UNAVAILABLE);
        }
        MeResponse profile = authService.profile((CurrentUser) authentication.getPrincipal());
        return new LoginResponse(
                profile.getUser(),
                authenticatedAt
        );
    }

    @GetMapping("/me")
    public MeResponse me() {
        return authService.profile(currentUserProvider.getRequiredUserForPasswordChange());
    }

    @PostMapping("/logout")
    public LogoutResponse logout(HttpServletRequest request, HttpServletResponse response) {
        CurrentUser currentUser = currentUserProvider.getRequiredUserForPasswordChange();
        notificationService.disableCurrentSessionDevices(currentUser, request);
        authService.recordLogout(currentUser, "LOGOUT");
        SecurityContextHolder.clearContext();
        invalidateSession(request);
        csrfTokenRepository.saveToken(null, request, response);
        return new LogoutResponse();
    }

    @PostMapping("/logout-all")
    public LogoutResponse logoutAll(HttpServletRequest request, HttpServletResponse response) {
        CurrentUser currentUser = currentUserProvider.getRequiredUserForPasswordChange();
        notificationService.disableCurrentSessionDevices(currentUser, request);
        notificationService.disableAllUserDevices(currentUser.getUserId());
        authService.logoutAll(currentUser.getUsername());
        authService.recordLogout(currentUser, "LOGOUT_ALL");
        SecurityContextHolder.clearContext();
        invalidateSession(request);
        csrfTokenRepository.saveToken(null, request, response);
        return new LogoutResponse();
    }

    private void invalidateSession(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
    }
}
