package com.iiitbasar.placement.config;

import com.iiitbasar.placement.security.PasswordVersion;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import org.springframework.http.HttpMethod;

import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;

import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;

import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;

import org.springframework.security.web.SecurityFilterChain;

import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.time.Duration;
import java.util.Base64;
import java.util.List;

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

    /**
     * Websites whose scripts may call this API, as exact addresses separated by commas. In development it is
     * empty, because the Vite proxy makes everything one address.
     */
    @Bean
    public CorsConfigurationSource corsConfigurationSource(
            @Value("${app.cors.allowed-origins}") List<String> origins) {

        for (String origin : origins) {
            if (!origin.matches("https?://[a-z0-9.-]+(:\\d+)?")) {
                throw new IllegalArgumentException(
                    "CORS_ALLOWED_ORIGINS needs addresses such as https://placement.example.com, "
                        + "without a path, a slash at the end or a *");
            }
        }

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();

        if (!origins.isEmpty()) {
            CorsConfiguration configuration = new CorsConfiguration();
            configuration.setAllowedOrigins(origins);
            configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE"));
            configuration.setAllowedHeaders(List.of("Authorization", "Content-Type"));
            configuration.setMaxAge(Duration.ofHours(1));
            source.registerCorsConfiguration("/api/**", configuration);
        }

        return source;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            JwtAuthenticationConverter converter) throws Exception {

        http
            // Safe without: the login token is sent in a header, never in a cookie.
            .csrf(csrf -> csrf.disable())

            // Uses the CorsConfigurationSource below.
            .cors(Customizer.withDefaults())

            .sessionManagement(session ->
                session.sessionCreationPolicy(
                    SessionCreationPolicy.STATELESS
                )
            )

            .authorizeHttpRequests(auth -> auth

                .requestMatchers(
                    HttpMethod.POST,
                    "/api/auth/register",
                    "/api/auth/register/confirm",
                    "/api/auth/login",
                    "/api/auth/forgot-password",
                    "/api/auth/reset-password"
                ).permitAll()

                .requestMatchers(HttpMethod.GET, "/api/health", "/api/health/ready").permitAll()

                .requestMatchers(HttpMethod.GET, "/api/auth/me", "/api/branches").authenticated()

                // Every role has notifications. The owner is the user in the token.
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/notifications",
                    "/api/notifications/unread-count"
                ).authenticated()

                .requestMatchers(
                    HttpMethod.PATCH,
                    "/api/notifications/*/read",
                    "/api/notifications/read-all"
                ).authenticated()

                .requestMatchers("/api/notifications/**")
                    .denyAll()

                .requestMatchers(
                    "/api/students/me",
                    "/api/students/me/skills",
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

                // Only the student who got an offer can answer it.
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/students/me/offers",
                    "/api/students/me/offers/*"
                ).hasRole("STUDENT")

                .requestMatchers(
                    HttpMethod.PATCH,
                    "/api/students/me/offers/*/accept",
                    "/api/students/me/offers/*/decline"
                ).hasRole("STUDENT")

                .requestMatchers(
                    HttpMethod.GET,
                    "/api/students/me/resumes",
                    "/api/students/me/resumes/*/file"
                ).hasRole("STUDENT")

                .requestMatchers(HttpMethod.GET, "/api/students/me/placement-policy")
                    .hasRole("STUDENT")

                .requestMatchers(HttpMethod.GET, "/api/students/me/calendar")
                    .hasRole("STUDENT")

                .requestMatchers(HttpMethod.POST, "/api/students/me/resumes")
                    .hasRole("STUDENT")

                .requestMatchers(HttpMethod.PATCH, "/api/students/me/resumes/*/default")
                    .hasRole("STUDENT")

                .requestMatchers(HttpMethod.DELETE, "/api/students/me/resumes/*")
                    .hasRole("STUDENT")

                .requestMatchers(HttpMethod.GET, "/api/students")
                    .hasRole("TPO")

                .requestMatchers("/api/students/**")
                    .denyAll()

                // TPO monitors applications but cannot change them.
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/tpo/applications",
                    "/api/tpo/applications/*",
                    "/api/tpo/applications/*/resume"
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

                // The same for recruitment rounds.
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/tpo/recruitment",
                    "/api/tpo/recruitment/*"
                ).hasRole("TPO")

                .requestMatchers("/api/tpo/recruitment/**")
                    .denyAll()

                // The same for offers. One * also covers /summary.
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/tpo/offers",
                    "/api/tpo/offers/*"
                ).hasRole("TPO")

                .requestMatchers("/api/tpo/offers/**")
                    .denyAll()

                // Numbers and downloads. Nothing here changes a record.
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/tpo/analytics",
                    "/api/tpo/reports/*",
                    "/api/tpo/calendar"
                ).hasRole("TPO")

                .requestMatchers(
                    HttpMethod.GET,
                    "/api/company/analytics",
                    "/api/company/reports/*",
                    "/api/company/calendar"
                ).hasRole("COMPANY")

                .requestMatchers(
                    "/api/tpo/analytics/**",
                    "/api/tpo/reports/**",
                    "/api/tpo/calendar/**",
                    "/api/company/analytics/**",
                    "/api/company/reports/**",
                    "/api/company/calendar/**"
                ).denyAll()

                // Nobody can change the audit log, not even the TPO.
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/tpo/audit-logs",
                    "/api/tpo/audit-logs/*"
                ).hasRole("TPO")

                .requestMatchers("/api/tpo/audit-logs/**")
                    .denyAll()

                // One policy: it is read and replaced, never added or deleted.
                .requestMatchers(HttpMethod.GET, "/api/tpo/placement-policy")
                    .hasRole("TPO")

                .requestMatchers(HttpMethod.PUT, "/api/tpo/placement-policy")
                    .hasRole("TPO")

                .requestMatchers("/api/tpo/placement-policy/**")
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

                // Releasing one is under /api/company/applications/{id}/offers, covered above.
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/company/offers",
                    "/api/company/offers/*"
                ).hasRole("COMPANY")

                .requestMatchers(HttpMethod.PATCH, "/api/company/offers/*/revoke")
                    .hasRole("COMPANY")

                .requestMatchers("/api/company/offers/**")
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

                // Spring's error page. The error itself was decided before.
                .requestMatchers("/error").permitAll()

                // A new endpoint works only after it has been added above.
                .anyRequest().denyAll()
            )

            .oauth2ResourceServer(oauth2 ->
                oauth2.jwt(jwt ->
                    jwt.jwtAuthenticationConverter(converter)
                )
            );

        return http.build();
    }
}