package com.an.cob.ms.rail.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableConfigurationProperties(ConfigServerSecurityProperties.class)
public class SecurityConfig {

    static final String ROLE_CONFIG_CLIENT = "CONFIG_CLIENT";
    static final String ROLE_CONFIG_ADMIN = "CONFIG_ADMIN";

    private static final String[] PUBLIC_GET_ENDPOINTS = {
            "/actuator/health",
            "/actuator/health/**",
            "/actuator/info"
    };

    private static final String[] ADMIN_POST_ENDPOINTS = {
            "/encrypt",
            "/encrypt/**",
            "/actuator/busrefresh",
            "/actuator/busrefresh/**"
    };

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {

        http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth

                        .requestMatchers(HttpMethod.GET, PUBLIC_GET_ENDPOINTS).permitAll()
                        .requestMatchers("/error").permitAll()
                        .requestMatchers("/decrypt", "/decrypt/**").denyAll()
                        .requestMatchers(HttpMethod.POST, ADMIN_POST_ENDPOINTS).hasRole(ROLE_CONFIG_ADMIN)
                        .requestMatchers("/actuator/**").denyAll()
                        .requestMatchers(HttpMethod.GET, "/**")
                        .hasAnyRole(ROLE_CONFIG_CLIENT, ROLE_CONFIG_ADMIN)
                        .anyRequest().denyAll()
                )
                .httpBasic(Customizer.withDefaults());

        return http.build();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    @Bean
    UserDetailsService userDetailsService(
            ConfigServerSecurityProperties properties,
            PasswordEncoder encoder) {

        return new InMemoryUserDetailsManager(

                User.withUsername(properties.configClient().username())
                        .password(encoder.encode(properties.configClient().password()))
                        .roles(ROLE_CONFIG_CLIENT)
                        .build(),

                User.withUsername(properties.admin().username())
                        .password(encoder.encode(properties.admin().password()))
                        .roles(ROLE_CONFIG_ADMIN)
                        .build()
        );
    }
}
