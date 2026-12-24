package com.an.cob.ms.rail.controller;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.context.config.annotation.RefreshScope;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/users")
@RefreshScope
public class ConfigRefreshTestController {

    @Value("${test.busrefresh.message:Default fallback message}")
    private String message;

    @GetMapping("/test-config")
    @PreAuthorize("principal.claims['roles']?.contains('ROLE_USER')")
    public String getMessage() {
        return message;
    }
}