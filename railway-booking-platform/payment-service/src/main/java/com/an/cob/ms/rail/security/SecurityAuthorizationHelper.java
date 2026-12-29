package com.an.cob.ms.rail.security;

import com.an.cob.ms.rail.exception.ForbiddenAccessException;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

@Component
public class SecurityAuthorizationHelper {

    public String extractAuthenticatedUserId(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new ForbiddenAccessException("Unauthenticated access");
        }
        Object principal = authentication.getPrincipal();
        if (principal instanceof Jwt jwt) {
            String userId = jwt.getClaimAsString("userId");
            if (userId != null && !userId.isBlank()) {
                return userId;
            }
            if (jwt.getSubject() != null && !jwt.getSubject().isBlank()) {
                return jwt.getSubject();
            }
        }
        return authentication.getName();
    }

    public boolean isAdminOrService(Authentication authentication) {
        if (authentication == null || authentication.getAuthorities() == null) {
            return false;
        }
        return authentication.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()) || "ROLE_SERVICE".equals(a.getAuthority()));
    }

    public void assertOwnerOrAdmin(String targetUserId, Authentication authentication) {
        if (isAdminOrService(authentication)) {
            return;
        }
        String authenticatedUserId = extractAuthenticatedUserId(authentication);
        if (targetUserId == null || !targetUserId.equals(authenticatedUserId)) {
            throw new ForbiddenAccessException("You are not authorized to access another user's payment resources");
        }
    }
}
