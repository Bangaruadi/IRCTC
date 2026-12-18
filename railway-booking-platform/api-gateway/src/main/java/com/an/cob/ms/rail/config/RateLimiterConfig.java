package com.an.cob.ms.rail.config;

import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.server.reactive.ServerHttpRequest;
import reactor.core.publisher.Mono;

import java.net.InetSocketAddress;

//1st type
/*
* Client (49.37.120.15)
       |
       v
Nginx / AWS Load Balancer
       |
       | X-Forwarded-For: 49.37.120.15
       v
Spring Cloud Gateway
       |
       v
Auth Service / User Service
* */

//2nd type
/*
* * Client (49.37.120.15)
       |
       v   request.getRemoteAddress()
Spring Cloud Gateway
       |
       v
Auth Service / User Service
* */
//for my understanding added or tried both
@Configuration
public class RateLimiterConfig {

    @Bean
    public KeyResolver userIpKeyResolver() {

        return exchange -> {

            ServerHttpRequest request = exchange.getRequest();

            InetSocketAddress remoteAddress =
                    request.getRemoteAddress();

            String remoteIp =
                    remoteAddress != null
                            && remoteAddress.getAddress() != null
                            ? remoteAddress.getAddress().getHostAddress()
                            : "unknown-client";

            // Only trust X-Forwarded-For when the immediate
            // connection originates from a trusted reverse proxy.
            if (isTrustedProxy(remoteIp)) {

                String forwardedFor = request.getHeaders()
                        .getFirst("X-Forwarded-For");

                if (forwardedFor != null && !forwardedFor.isBlank()) {

                    String clientIp = forwardedFor
                            .split(",")[0]
                            .trim();

                    if (!clientIp.isEmpty()) {
                        return Mono.just(clientIp);
                    }
                }
            }

            return Mono.just(remoteIp);
        };
    }

    private boolean isTrustedProxy(String remoteIp) {

        // Example only: replace with your actual trusted
        // reverse proxy IP addresses or CIDR-based validation.
        return "127.0.0.1".equals(remoteIp)
                || "10.0.0.5".equals(remoteIp);
    }
}