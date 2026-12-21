package com.service.teammanagementv2.common.security;

import com.service.teammanagementv2.common.exception.BusinessException;
import com.service.teammanagementv2.common.exception.ErrorCode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CurrentUserProviderTest {

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void returnsThePrincipalRestoredFromSessionWithoutLoadingAccount() {
        CurrentUser principal = new CurrentUser(7L, "leader.team1", UserRole.LEADER, 3L, 4L);

        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(principal, null, List.of())
        );

        assertThat(new CurrentUserProvider().getRequiredUser()).isSameAs(principal);
    }

    @Test
    void rejectsRequestsWithoutAnAuthenticatedCurrentUserPrincipal() {
        assertThatThrownBy(() -> new CurrentUserProvider().getRequiredUser())
                .isInstanceOfSatisfying(BusinessException.class,
                        exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.AUTH_UNAUTHORIZED));
    }
}
