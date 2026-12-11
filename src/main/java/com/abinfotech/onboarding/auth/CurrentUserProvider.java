package com.abinfotech.onboarding.auth;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/** Reads the logged-in caller from the security context. */
@Component
public class CurrentUserProvider {

    public CurrentUser get() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth instanceof UserAuthentication ua) {
            return ua.getPrincipal();
        }
        throw new UnauthorizedException("Not authenticated");
    }
}
