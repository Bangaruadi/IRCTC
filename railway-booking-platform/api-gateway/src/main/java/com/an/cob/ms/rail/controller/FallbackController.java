package com.an.cob.ms.rail.controller;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

@RestController
@Slf4j
public class FallbackController {

    /**
     * Fallback response handler when downstream Auth/OTP services are unavailable or timing out.
     */
    @RequestMapping("/fallback/auth-service")
    public Mono<ResponseEntity<?>> authServiceFallback() {
        log.error("Auth-service fallback triggered. Downstream system is offline or slow.");

        Map<String, Object> errorResponse = new HashMap<>();
        errorResponse.put("timestamp", Instant.now().toString());
        errorResponse.put("status", HttpStatus.SERVICE_UNAVAILABLE.value());
        errorResponse.put("code", "ERR_SERVICE_UNAVAILABLE");
        errorResponse.put("message", "The Authentication and OTP service is temporarily unavailable. Please try again in a few moments.");
        errorResponse.put("path", "/auth");

        return Mono.just(ResponseEntity
                .status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(errorResponse));
    }
}