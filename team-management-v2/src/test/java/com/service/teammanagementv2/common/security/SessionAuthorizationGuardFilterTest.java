package com.service.teammanagementv2.common.security;

import com.service.teammanagementv2.common.api.DataResponseFactory;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import tools.jackson.databind.ObjectMapper;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class SessionAuthorizationGuardFilterTest {

    private final CurrentUserProvider currentUserProvider = mock(CurrentUserProvider.class);
    private final SessionRevocationService sessionRevocationService = mock(SessionRevocationService.class);
    private final SessionAuthorizationGuardFilter filter = new SessionAuthorizationGuardFilter(
            currentUserProvider,
            sessionRevocationService,
            mock(DataResponseFactory.class),
            mock(ObjectMapper.class)
    );

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void csrfRefreshAllowsAnExistingForcedPasswordSession() throws Exception {
        authenticatedSession();
        FilterChain chain = mock(FilterChain.class);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/service/auth/csrf");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, chain);

        verify(chain).doFilter(request, response);
        verifyNoInteractions(currentUserProvider);
    }

    @Test
    void loginAllowsReplacingAnExistingForcedPasswordSession() throws Exception {
        authenticatedSession();
        FilterChain chain = mock(FilterChain.class);
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/service/auth/login");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, chain);

        verify(chain).doFilter(request, response);
        verifyNoInteractions(currentUserProvider);
    }

    @Test
    void passwordChangeEndpointStillValidatesTheSession() throws Exception {
        authenticatedSession();
        FilterChain chain = mock(FilterChain.class);
        MockHttpServletRequest request = authenticatedRequest("PUT", "/service/users/me/password", true);
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, chain);

        verify(currentUserProvider).getRequiredUser();
        verify(chain).doFilter(request, response);
    }

    @Test
    void businessEndpointsStillRequireNormalAuthorization() throws Exception {
        authenticatedSession();
        FilterChain chain = mock(FilterChain.class);
        MockHttpServletRequest request = authenticatedRequest("GET", "/service/contracts", false);
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, chain);

        verify(currentUserProvider).getRequiredUser();
        verify(chain).doFilter(request, response);
    }

    @Test
    void ignoresLegacyPasswordChangeFlagWithoutBypassingNormalAuthorization() throws Exception {
        authenticatedSession();
        FilterChain chain = mock(FilterChain.class);
        MockHttpServletRequest request = authenticatedRequest("GET", "/service/contracts", true);
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(200);
        verify(currentUserProvider).getRequiredUser();
        verify(chain).doFilter(request, response);
    }

    @Test
    void rejectsRedisRevokedSessionBeforeControllerRuns() throws Exception {
        authenticatedSession();
        FilterChain chain = mock(FilterChain.class);
        MockHttpServletRequest request = authenticatedRequest("GET", "/service/contracts", true);
        when(sessionRevocationService.isRevoked(request.getSession(false).getId())).thenReturn(true);
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        verify(currentUserProvider, never()).getRequiredUser();
        verify(chain, never()).doFilter(request, response);
    }

    private void authenticatedSession() {
        CurrentUser principal = new CurrentUser(1L, "member2", UserRole.USER, 1L);
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(principal, null, List.of())
        );
    }

    private MockHttpServletRequest authenticatedRequest(String method, String path, boolean mustChangePassword) {
        MockHttpServletRequest request = new MockHttpServletRequest(method, path);
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(SessionAuthorizationGuardFilter.class.getName() + ".mustChangePassword", mustChangePassword);
        request.setSession(session);
        when(sessionRevocationService.isRevoked(session.getId())).thenReturn(false);
        return request;
    }
}
