package com.iiitbasar.placement.config;

import com.iiitbasar.placement.security.PasswordVersion;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import org.springframework.http.HttpMethod;

import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;

import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;

import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;

import org.springframework.security.web.SecurityFilterChain;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.util.Base64;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public SecretKey jwtSecretKey(
            @Value("${app.jwt.secret}") String secret) {

        byte[] keyBytes = Base64.getDecoder().decode(secret);

        if (keyBytes.length < 32) {
            throw new IllegalArgumentException(
                    "JWT secret must contain at least 32 bytes"
            );
        }

        return new SecretKeySpec(keyBytes, "HmacSHA256");
    }

    @Bean
    public JwtEncoder jwtEncoder(SecretKey secretKey) {

        return NimbusJwtEncoder
                .withSecretKey(secretKey)
                .algorithm(MacAlgorithm.HS256)
                .build();
    }

    @Bean
    public JwtDecoder jwtDecoder(
            SecretKey secretKey,
            PasswordVersion passwordVersion) {

        NimbusJwtDecoder decoder = NimbusJwtDecoder
                .withSecretKey(secretKey)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();

        decoder.setJwtValidator(
                new DelegatingOAuth2TokenValidator<>(
                        JwtValidators.createDefaultWithIssuer(
                                "campus-placement"
                        ),
                        passwordVersion
                )
        );

        return decoder;
    }

    @Bean
    public JwtAuthenticationConverter jwtAuthenticationConverter() {

        JwtGrantedAuthoritiesConverter authoritiesConverter =
                new JwtGrantedAuthoritiesConverter();

        authoritiesConverter.setAuthoritiesClaimName("role");
        authoritiesConverter.setAuthorityPrefix("ROLE_");

        JwtAuthenticationConverter converter =
                new JwtAuthenticationConverter();

        converter.setJwtGrantedAuthoritiesConverter(
                authoritiesConverter
        );

        return converter;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            JwtAuthenticationConverter converter) throws Exception {

        http
            .csrf(csrf -> csrf.disable())

            .sessionManagement(session ->
                session.sessionCreationPolicy(
                    SessionCreationPolicy.STATELESS
                )
            )

            .authorizeHttpRequests(auth -> auth

                .requestMatchers(
                    HttpMethod.POST,
                    "/api/auth/register",
                    "/api/auth/login",
                    "/api/auth/forgot-password",
                    "/api/auth/reset-password"
                ).permitAll()

                .requestMatchers("/api/users/**")
                    .hasRole("TPO")

                .requestMatchers(
                    "/api/students/me",
                    "/api/students/me/dashboard",
                    "/api/students/me/applications",
                    "/api/students/me/applications/**"
                ).hasRole("STUDENT")

                // Students can only read their interviews. Anything else under
                // /api/students falls through to denyAll below.
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/students/me/interviews",
                    "/api/students/me/interviews/*"
                ).hasRole("STUDENT")

                .requestMatchers(HttpMethod.GET, "/api/students")
                    .hasRole("TPO")

                .requestMatchers("/api/students/**")
                    .denyAll()

                // TPO monitors applications but cannot change them.
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/tpo/applications",
                    "/api/tpo/applications/*"
                ).hasRole("TPO")

                .requestMatchers("/api/tpo/applications/**")
                    .denyAll()

                // The same for interviews.
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/tpo/interviews",
                    "/api/tpo/interviews/*"
                ).hasRole("TPO")

                .requestMatchers("/api/tpo/interviews/**")
                    .denyAll()

                .requestMatchers(HttpMethod.GET, "/api/tpo/students/*")
                    .hasRole("TPO")

                .requestMatchers(
                    HttpMethod.PATCH,
                    "/api/tpo/students/*/verify",
                    "/api/tpo/students/*/reject"
                ).hasRole("TPO")

                .requestMatchers("/api/tpo/students/**")
                    .denyAll()

                .requestMatchers("/api/tpo/**")
                    .hasRole("TPO")

                .requestMatchers("/api/companies/me")
                    .hasRole("COMPANY")

                .requestMatchers("/api/companies/**")
                    .denyAll()

                .requestMatchers(
                    "/api/company/dashboard",
                    "/api/company/jobs",
                    "/api/company/jobs/**",
                    "/api/company/applications",
                    "/api/company/applications/**"
                ).hasRole("COMPANY")

                // Scheduling and listing under /api/company/applications/{id}/interviews
                // is covered by /api/company/applications/** above.
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/company/interviews",
                    "/api/company/interviews/*"
                ).hasRole("COMPANY")

                .requestMatchers(HttpMethod.PUT, "/api/company/interviews/*")
                    .hasRole("COMPANY")

                .requestMatchers(
                    HttpMethod.PATCH,
                    "/api/company/interviews/*/complete",
                    "/api/company/interviews/*/cancel"
                ).hasRole("COMPANY")

                .requestMatchers("/api/company/interviews/**")
                    .denyAll()

                // Companies ask for slots here. The TPO manages slots and decides
                // under /api/tpo, covered by /api/tpo/** above.
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/company/slots/available",
                    "/api/company/booking-requests",
                    "/api/company/booking-requests/*"
                ).hasRole("COMPANY")

                .requestMatchers(HttpMethod.POST, "/api/company/booking-requests")
                    .hasRole("COMPANY")

                .requestMatchers(
                    HttpMethod.PATCH,
                    "/api/company/booking-requests/*/cancel"
                ).hasRole("COMPANY")

                .requestMatchers(
                    "/api/company/slots/**",
                    "/api/company/booking-requests/**"
                ).denyAll()

                // Companies and students can only read drives. The TPO manages
                // them under /api/tpo/drives, covered by /api/tpo/** above.
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/company/drives",
                    "/api/company/drives/*"
                ).hasRole("COMPANY")

                .requestMatchers(
                    HttpMethod.GET,
                    "/api/drives",
                    "/api/drives/*"
                ).hasRole("STUDENT")

                .requestMatchers("/api/company/drives/**", "/api/drives/**")
                    .denyAll()

                .requestMatchers(
                    HttpMethod.GET,
                    "/api/jobs",
                    "/api/jobs/*"
                ).hasRole("STUDENT")

                .requestMatchers(HttpMethod.POST, "/api/jobs/*/apply")
                    .hasRole("STUDENT")

                .requestMatchers("/api/jobs/**")
                    .denyAll()

                .anyRequest().authenticated()
            )

            .oauth2ResourceServer(oauth2 ->
                oauth2.jwt(jwt ->
                    jwt.jwtAuthenticationConverter(converter)
                )
            );

        return http.build();
    }
}