package com.an.cob.ms.rail.gateway;

import com.an.cob.ms.rail.dto.GatewayOrderResult;
import com.an.cob.ms.rail.dto.PaymentProvider;
import com.an.cob.ms.rail.exception.AllGatewayUnavailableException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Multi-gateway failover router using Resilience4j Circuit Breaker chain:
 * Razorpay (primary) -> PayU (secondary) -> CCavenue (tertiary) -> 503 Service Unavailable + Retry-After.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class GatewayRoutingService {

    private static final List<PaymentProvider> FAILOVER_ORDER = List.of(
            PaymentProvider.RAZORPAY,
            PaymentProvider.PAYU,
            PaymentProvider.CCAVENUE
    );

    private final List<PaymentGatewayProvider> providers;
    private final CircuitBreakerRegistry circuitBreakerRegistry;

    public GatewayOrderResult createOrderWithFailover(
            String bookingId,
            BigDecimal totalAmount,
            String currency,
            Instant expiresAt
    ) {
        Map<PaymentProvider, PaymentGatewayProvider> providerMap = providers.stream()
                .collect(Collectors.toMap(PaymentGatewayProvider::providerType, Function.identity()));

        for (PaymentProvider providerType : FAILOVER_ORDER) {
            PaymentGatewayProvider provider = providerMap.get(providerType);
            if (provider == null) {
                continue;
            }
            CircuitBreaker cb = circuitBreakerRegistry.circuitBreaker(cbNameFor(providerType));
            try {
                return cb.executeSupplier(() -> provider.createOrder(bookingId, totalAmount, currency, expiresAt));
            } catch (Exception ex) {
                log.warn("[payment-service] Gateway {} failed/open for bookingId={} ({}); failing over to next gateway",
                        providerType, bookingId, ex.getMessage());
            }
        }

        throw new AllGatewayUnavailableException(
                "All payment gateways (Razorpay, PayU, CCavenue) are temporarily unavailable. Please retry.",
                15L
        );
    }

    public PaymentGatewayProvider getProvider(PaymentProvider providerType) {
        return providers.stream()
                .filter(p -> p.providerType() == providerType)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unsupported payment provider: " + providerType));
    }

    private String cbNameFor(PaymentProvider provider) {
        return switch (provider) {
            case RAZORPAY -> "razorpayCB";
            case PAYU -> "payuCB";
            case CCAVENUE -> "ccavenueCB";
        };
    }
}