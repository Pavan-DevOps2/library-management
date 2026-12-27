package com.library.management.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

public final class SecurityUtils {
    private SecurityUtils() {}

    public static AuthenticatedLibraryPrincipal getCurrentPrincipal() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AuthenticatedLibraryPrincipal principal) {
            return principal;
        }
        return null;
    }

    public static String getCurrentUsername() {
        AuthenticatedLibraryPrincipal p = getCurrentPrincipal();
        return p != null ? p.username() : "system";
    }
}
