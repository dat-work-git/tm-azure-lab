package com.service.teammanagementv2.auth.service;

import com.service.teammanagementv2.auth.dto.LoginRequest;
import com.service.teammanagementv2.auth.dto.AuthUserResponse;
import com.service.teammanagementv2.auth.dto.MeResponse;
import com.service.teammanagementv2.common.exception.BusinessException;
import com.service.teammanagementv2.common.exception.ErrorCode;
import com.service.teammanagementv2.common.security.CurrentUser;
import com.service.teammanagementv2.common.security.SessionRevocationService;
import com.service.teammanagementv2.common.security.LoginRateLimiter;
import com.service.teammanagementv2.audit.service.AuthEventService;
import com.service.teammanagementv2.user.domain.UserAccount;
import com.service.teammanagementv2.user.repository.UserAccountRepository;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.dao.DataAccessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;

@Service
@Transactional(readOnly = true)
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final AuthenticationManager authenticationManager;
    private final UserAccountRepository userRepository;
    private final SessionRevocationService sessionRevocationService;
    private final PasswordEncoder passwordEncoder;
    private final LoginRateLimiter loginRateLimiter;
    private final AuthEventService authEventService;

    public AuthService(
            AuthenticationManager authenticationManager,
            UserAccountRepository userRepository,
            SessionRevocationService sessionRevocationService,
            PasswordEncoder passwordEncoder,
            LoginRateLimiter loginRateLimiter,
            AuthEventService authEventService
    ) {
        this.authenticationManager = authenticationManager;
        this.userRepository = userRepository;
        this.sessionRevocationService = sessionRevocationService;
        this.passwordEncoder = passwordEncoder;
        this.loginRateLimiter = loginRateLimiter;
        this.authEventService = authEventService;
    }

    @Transactional
    public Authentication authenticate(LoginRequest request) {
        return authenticate(request, null);
    }

    @Transactional
    public Authentication authenticate(LoginRequest request, String clientIp) {
        try {
            loginRateLimiter.checkAllowed(request.getUsername(), clientIp);
        } catch (DataAccessException exception) {
            throw new BusinessException(ErrorCode.SESSION_STORE_UNAVAILABLE);
        }
        try {
            Authentication authentication = authenticationManager.authenticate(
                    UsernamePasswordAuthenticationToken.unauthenticated(
                            request.getUsername().trim(),
                            request.getPassword()
                    )
            );
            CurrentUser currentUser = (CurrentUser) authentication.getPrincipal();
            UserAccount user = userRepository.findById(currentUser.getUserId())
                    .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));
            user.markLogin(Instant.now());
            recordAuthEvent(user.getId(), request.getUsername(), "LOGIN", "SUCCESS", null, clientIp);
            try {
                loginRateLimiter.clear(request.getUsername(), clientIp);
            } catch (DataAccessException exception) {
                throw new BusinessException(ErrorCode.SESSION_STORE_UNAVAILABLE);
            }
            return authentication;
        } catch (LockedException exception) {
            recordAuthEvent(null, request.getUsername(), "LOGIN", "FAILURE", ErrorCode.AUTH_ACCOUNT_LOCKED.getCode(), clientIp);
            throw new BusinessException(ErrorCode.AUTH_ACCOUNT_LOCKED);
        } catch (DisabledException exception) {
            recordAuthEvent(null, request.getUsername(), "LOGIN", "FAILURE", ErrorCode.AUTH_ACCOUNT_INACTIVE.getCode(), clientIp);
            throw new BusinessException(ErrorCode.AUTH_ACCOUNT_INACTIVE);
        } catch (BadCredentialsException exception) {
            try {
                loginRateLimiter.registerFailure(request.getUsername(), clientIp);
            } catch (DataAccessException redisException) {
                throw new BusinessException(ErrorCode.SESSION_STORE_UNAVAILABLE);
            }
            recordAuthEvent(null, request.getUsername(), "LOGIN", "FAILURE", ErrorCode.AUTH_BAD_CREDENTIALS.getCode(), clientIp);
            throw new BusinessException(ErrorCode.AUTH_BAD_CREDENTIALS);
        } catch (AuthenticationServiceException exception) {
            recordAuthEvent(null, request.getUsername(), "LOGIN", "FAILURE", ErrorCode.SESSION_STORE_UNAVAILABLE.getCode(), clientIp);
            throw new BusinessException(ErrorCode.SESSION_STORE_UNAVAILABLE);
        }
    }

    @Transactional
    public void logoutAll(String username) {
        userRepository.findByUsernameIgnoreCase(username).ifPresent(UserAccount::revokeSessions);
        sessionRevocationService.revokeAll(username);
    }

    public void recordLogout(CurrentUser principal, String eventType) {
        recordAuthEvent(principal.getUserId(), principal.getUsername(), eventType, "SUCCESS", null, null);
    }

    @Transactional(readOnly = true)
    public MeResponse profile(CurrentUser principal) {
        UserAccount user = userRepository.findById(principal.getUserId())
                .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));
        return new MeResponse(new AuthUserResponse(user));
    }

    @Transactional
    public void changePassword(CurrentUser principal, String currentPassword, String newPassword) {
        UserAccount user = userRepository.findById(principal.getUserId())
                .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));
        if (!passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
            throw new BusinessException(ErrorCode.AUTH_CURRENT_PASSWORD_INVALID);
        }
        user.changePassword(passwordEncoder.encode(newPassword));
        sessionRevocationService.revokeAll(principal.getUsername());
    }

    private void recordAuthEvent(Long userId, String username, String eventType, String outcome,
                                 String reasonCode, String clientIp) {
        try {
            authEventService.record(userId, username, eventType, outcome, reasonCode, clientIp, null);
        } catch (RuntimeException exception) {
            log.warn("Unable to write auth event for username {}", username, exception);
        }
    }
}
