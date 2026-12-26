package com.an.cob.ms.rail.config;

import feign.RequestInterceptor;
import feign.RequestTemplate;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.UUID;

/**
 * Forwards security and tracing headers on all internal OpenFeign calls:
 * - X-Gateway-Identity: proves internal trusted hop to downstream GatewayOriginFilter
 * - Authorization: forwards caller's Bearer JWT token from SecurityContext or HTTP request
 * - X-Correlation-ID: preserves distributed correlation ID across synchronous hops
 */
@Component
public class FeignAuthForwardingInterceptor implements RequestInterceptor {

    private static final String GATEWAY_IDENTITY_HEADER = "X-Gateway-Identity";
    private static final String CORRELATION_ID_HEADER = "X-Correlation-ID";

    @Value("${internal.gateway.secret}")
    private String gatewayInternalSecret;

    @Override
    public void apply(RequestTemplate template) {
        template.header(GATEWAY_IDENTITY_HEADER, gatewayInternalSecret);

        String authHeader = resolveAuthorizationHeader();
        if (authHeader != null && !authHeader.isBlank()) {
            template.header(HttpHeaders.AUTHORIZATION, authHeader);
        }

        String correlationId = resolveCorrelationId();
        template.header(CORRELATION_ID_HEADER, correlationId);
    }

    private String resolveAuthorizationHeader() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication instanceof JwtAuthenticationToken jwtAuth && jwtAuth.getToken() != null) {
            return "Bearer " + jwtAuth.getToken().getTokenValue();
        }
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
            String header = attrs.getRequest().getHeader(HttpHeaders.AUTHORIZATION);
            if (header != null && !header.isBlank()) {
                return header;
            }
        }
        return null;
    }

    private String resolveCorrelationId() {
        String mdcCorrelation = MDC.get(CORRELATION_ID_HEADER);
        if (mdcCorrelation != null && !mdcCorrelation.isBlank()) {
            return mdcCorrelation;
        }
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
            String header = attrs.getRequest().getHeader(CORRELATION_ID_HEADER);
            if (header != null && !header.isBlank()) {
                return header;
            }
        }
        return UUID.randomUUID().toString();
    }
}
