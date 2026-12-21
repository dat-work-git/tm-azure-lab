package com.service.teammanagementv2.common.security;

import com.service.teammanagementv2.common.exception.BusinessException;
import com.service.teammanagementv2.common.exception.ErrorCode;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

@Component
public class CurrentUserProvider {

    public CurrentUser getRequiredUser() {
        return getAuthenticatedPrincipal();
    }

    public CurrentUser getRequiredUserForPasswordChange() {
        return getAuthenticatedPrincipal();
    }

    private CurrentUser getAuthenticatedPrincipal() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            throw new BusinessException(ErrorCode.AUTH_UNAUTHORIZED);
        }

        if (!(authentication.getPrincipal() instanceof CurrentUser)) {
            throw new BusinessException(ErrorCode.AUTH_UNAUTHORIZED);
        }

        return (CurrentUser) authentication.getPrincipal();
    }
}
