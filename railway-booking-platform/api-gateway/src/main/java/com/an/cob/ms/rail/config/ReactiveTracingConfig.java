package com.an.cob.ms.rail.config;

import jakarta.annotation.PostConstruct;
import org.springframework.context.annotation.Configuration;
import reactor.core.publisher.Hooks;

@Configuration
public class ReactiveTracingConfig {

    @PostConstruct
    public void init(){
        //This hook ensures Micrometer propagates Trace Context across reactive threads as well
        Hooks.enableAutomaticContextPropagation();
    }
}
