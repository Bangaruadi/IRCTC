package com.an.cob.ms.rail.security;

import com.an.cob.ms.rail.exception.ForbiddenAccessException;
import org.apache.commons.lang3.StringUtils;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/**
 * Banking-grade authorization and PII protection utilities:
 * - Enforces strict IDOR protection (caller JWT subject must match resource owner unless ADMIN).
 * - Masks government ID numbers so raw PII is never persisted in cleartext or leaked in responses.
 */
@Component
public class SecurityAuthorizationHelper {

    private static final String ROLE_ADMIN = "ROLE_ADMIN";

    public String extractAuthenticatedUserId(Authentication authentication){
        if(authentication == null || !(authentication.getPrincipal() instanceof Jwt jwt)){
            throw new ForbiddenAccessException("Missing autheticated JWT principal");
        }
        String subject = jwt.getSubject();
        if(StringUtils.isBlank(subject)){
            throw new ForbiddenAccessException("JWT missing with subject");
        }
        return subject;
    }

    public void assertOwnerOrAdmin(String targetUserId, Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof Jwt jwt)) {
            throw new ForbiddenAccessException("Missing authenticated JWT principal");
        }

        boolean isAdmin = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(ROLE_ADMIN::equals);

        if (isAdmin) {
            return;
        }

        String subject = jwt.getSubject();
        if (subject == null || !subject.equals(targetUserId)) {
            throw new ForbiddenAccessException("Access denied: cannot access another user's resource");
        }
    }

    public String maskIdNumber(String rawIdNumber) {
        if (rawIdNumber == null || rawIdNumber.isBlank()) {
            return null;
        }
        String cleaned = rawIdNumber.trim().replaceAll("\\s+", "");
        if (cleaned.length() <= 4) {
            return "XXXX";
        }
        int maskedLength = cleaned.length() - 4;
        return "X".repeat(maskedLength) + cleaned.substring(maskedLength);
    }
}
