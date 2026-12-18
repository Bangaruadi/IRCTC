package com.an.cob.ms.rail.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.cloud.gateway.filter.factory.AbstractGatewayFilterFactory;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;

@Component
public class GatewayIdentityFilter extends AbstractGatewayFilterFactory<GatewayIdentityFilter.Config> {

    @Value("${internal.gateway.secret}")
    private String gatewayInternalSecret;

    public GatewayIdentityFilter() {
        super(Config.class);
    }

    @Override
    public GatewayFilter apply(Config config) {
        return (exchange, chain) -> {
            // Sanitize: Remove spoofed header first, then insert genuine secret
            ServerHttpRequest mutatedRequest = exchange.getRequest().mutate()
                    .headers(httpHeaders -> {
                        httpHeaders.remove("X-Gateway-Identity");
                        httpHeaders.set("X-Gateway-Identity", gatewayInternalSecret);
                    })
                    .build();

            return chain.filter(exchange.mutate().request(mutatedRequest).build());
        };
    }

    public static class Config {
        // Add route-specific configuration fields here if needed (e.g., headerName)
    }
}
