package com.an.cob.ms.rail.config;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jwt.SignedJWT;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.apache.commons.lang.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.text.ParseException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;


/*uses this as filter while validating or verifing jwt token for */
@Component
@Log4j2
@RequiredArgsConstructor
public class JwtBlacklistValidationFilter implements GlobalFilter, Ordered {

    private static final String BEARER_PREFIX = "Bearer ";
    private static final AntPathMatcher PATH_MATCHER = new AntPathMatcher();

    private static final List<String> PUBLIC_PATHS = List.of(
            "/api/v1/auth/login",
            "/api/v1/auth/register",
            "/api/v1/auth/send-otp",
            "/api/v1/auth/refresh",
            "/actuator/**",
            "/api/v1/payments/webhook/**",
            "/api/v1/payments/checkout/**",
            "/api/v1/payments/simulator/**",
            "/api/v1/payments/methods"
    );

    private final ReactiveStringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final MeterRegistry meterRegistry;

    @Value("${app.security.blacklist-prefix:blacklist:at:}")
    private String blacklistPrefix;

    @Value("${app.security.user-blacklist-prefix:blacklist:user:}")
    private String userBlacklistPrefix;


    @Value("${app.security.blacklist-timeout-ms:150}")
    private long timeoutMs;

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String path = exchange.getRequest().getURI().getPath();
        if (isPublicPath(path)) {
            return chain.filter(exchange);
        }

        String token = extractBearerToken(exchange.getRequest().getHeaders().getFirst(HttpHeaders.AUTHORIZATION));
        if (token == null) {
            return chain.filter(exchange); // Let Spring Security handle missing/invalid auth uniformly
        }

        final String jti;
        final String subject;
        try {
            SignedJWT signedJWT = SignedJWT.parse(token);
            jti = signedJWT.getJWTClaimsSet().getJWTID();
            subject = signedJWT.getJWTClaimsSet().getSubject();
        } catch (ParseException ex) {
            log.warn("Malformed JWT structure on path={}", path);
            return writeError(exchange, HttpStatus.UNAUTHORIZED, "ERR_MALFORMED_TOKEN", "Malformed bearer token");
        }

        if (jti == null || jti.isBlank()) {
            return writeError(exchange, HttpStatus.UNAUTHORIZED, "ERR_MISSING_JTI", "Token missing jti claim");
        }

        //1. Prepare 2 non-blocking Redis checks
        Mono<Boolean> isTokenRevoked = redisTemplate.hasKey(blacklistPrefix + jti);  // for logout
        Mono<Boolean> isUserDeactivated = StringUtils.isNotBlank(subject) ? redisTemplate.hasKey(userBlacklistPrefix + subject) : Mono.just(false); //for deactivated

        //2. Run Both Redis checks in parallel and combine results into pair (tuple)
        return Mono.zip(isTokenRevoked , isUserDeactivated)
                //3. DOnt wait more than 150ms if Redis is slow/down
                .timeout(Duration.ofMillis(timeoutMs))

                //4. {important} Inspect both booleans
                .flatMap(tuple -> {
                    if (Boolean.TRUE.equals(tuple.getT1())) {
                        meterRegistry.counter("auth.blacklist.hit").increment();
                        log.warn("Rejected revoked token jti={} path={}", jti, path);
                        return writeError(exchange, HttpStatus.UNAUTHORIZED, "ERR_REVOKED_TOKEN", "Token has been revoked");
                    }
                    if(Boolean.TRUE.equals(tuple.getT2())){
                        meterRegistry.counter("auth.blacklist.user.hit").increment();
                        log.warn("Rejected token for deactivated user {} and path={}",subject,path);
                        return writeError(exchange, HttpStatus.UNAUTHORIZED, "ERR_ACCOUNT_DEACTIVATED", "Account has been deactivated");
                    }
                    meterRegistry.counter("auth.blacklist.miss").increment();
                    return chain.filter(exchange);
                })
                .onErrorResume(ex -> {
                    meterRegistry.counter("auth.blacklist.error").increment();
                    log.error("Blacklist check failed for path={}; failing open", path, ex);
                    return chain.filter(exchange);
                });
    }

    private boolean isPublicPath(String path) {
        return PUBLIC_PATHS.stream().anyMatch(pattern -> PATH_MATCHER.match(pattern, path));
    }

    private String extractBearerToken(String header) {
        if (header == null || header.length() <= BEARER_PREFIX.length()) {
            return null;
        }
        if (!header.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())) {
            return null;
        }
        String token = header.substring(BEARER_PREFIX.length()).trim();
        return token.isEmpty() ? null : token;
    }

    private Mono<Void> writeError(ServerWebExchange exchange, HttpStatus status, String code, String message) {
        var response = exchange.getResponse();
        response.setStatusCode(status);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);

        ErrorPayload payload = new ErrorPayload(
                Instant.now(),
                status.value(),
                code,
                message,
                exchange.getRequest().getURI().getPath()
        );

        byte[] bytes;
        try {
            bytes = objectMapper.writeValueAsBytes(payload);
        } catch (JsonProcessingException ex) {
            bytes = "{\"status\":401,\"code\":\"ERR_REVOKED_TOKEN\",\"message\":\"Unauthorized\"}".getBytes(StandardCharsets.UTF_8);
        }

        DataBuffer buffer = response.bufferFactory().wrap(bytes);
        return response.writeWith(Mono.just(buffer));
    }

    @Override
    public int getOrder() {
        return -50; // After tracing/correlation filter, before downstream routing
    }

    private record ErrorPayload(Instant timestamp, int status, String code, String message, String path) {
    }
}
