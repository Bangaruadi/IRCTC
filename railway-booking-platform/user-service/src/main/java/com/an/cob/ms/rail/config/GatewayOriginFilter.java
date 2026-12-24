package com.an.cob.ms.rail.config;


import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class GatewayOriginFilter extends OncePerRequestFilter {

    @Value("${internal.gateway.secret}")
    private String gatewayInternalExpectedSecret;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return path.startsWith("/actuator/")
                || path.startsWith("/v3/api-docs")
                || path.startsWith("/swagger-ui");
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        String gatewayHeader = request.getHeader("X-Gateway-Identity");

        // Constant-time comparison to prevent side-channel timing attacks
        boolean isValid = gatewayHeader != null && MessageDigest.isEqual(
                gatewayHeader.getBytes(StandardCharsets.UTF_8),
                gatewayInternalExpectedSecret.getBytes(StandardCharsets.UTF_8)
        );

        if (!isValid) {
            response.setStatus(HttpStatus.FORBIDDEN.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write("{\"error\":\"Forbidden:Direct invocation blocked. Access via API Gateway only.\"}");
            return;
        }

        filterChain.doFilter(request, response);
    }
}

