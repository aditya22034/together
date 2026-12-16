package com.together.config;

import com.together.account.SessionRepository;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Base64;
import java.util.Set;
import java.util.UUID;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.WebUtils;

@Configuration
class SecurityConfig {
    private static final Set<String> PUBLIC_AUTH = Set.of("/api/auth/register", "/api/auth/login",
            "/api/auth/refresh", "/api/auth/logout", "/api/auth/options", "/api/community",
            "/api/auth/verify-email", "/api/auth/password/forgot", "/api/auth/password/reset");

    @Bean
    PasswordEncoder passwords() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    SecretKey key(AppSettings settings) {
        return new SecretKeySpec(Base64.getDecoder().decode(settings.jwtSecret()), "HmacSHA256");
    }

    @Bean
    JwtEncoder jwtEncoder(SecretKey key) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(key));
    }

    @Bean
    JwtDecoder jwtDecoder(SecretKey key, SessionRepository sessions) {
        var decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        var standard = JwtValidators.createDefaultWithIssuer("together");
        decoder.setJwtValidator(jwt -> {
            var result = standard.validate(jwt);
            if (result.hasErrors()) {
                return result;
            }
            try {
                if (jwt.getExpiresAt() != null && jwt.getExpiresAt().isAfter(java.time.Instant.now())
                        && sessions.active(UUID.fromString(jwt.getId()), UUID.fromString(jwt.getSubject()))) {
                    return org.springframework.security.oauth2.core.OAuth2TokenValidatorResult.success();
                }
            } catch (IllegalArgumentException | NullPointerException ex) {
                // Reject tokens with missing or invalid session claims.
            }
            return org.springframework.security.oauth2.core.OAuth2TokenValidatorResult.failure(
                    new org.springframework.security.oauth2.core.OAuth2Error("invalid_token", "Session expired", null));
        });
        return decoder;
    }

    @Bean
    SecurityFilterChain security(HttpSecurity http, AppSettings settings) throws Exception {
        return http
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .csrf(csrf -> csrf.disable())
                .headers(headers -> headers
                        .contentSecurityPolicy(csp -> csp.policyDirectives(
                                "default-src 'self'; script-src 'self' https://www.youtube.com https://s.ytimg.com; style-src 'self' 'unsafe-inline'; "
                                + "img-src 'self' https: data:; font-src 'self'; frame-src https://www.youtube.com; "
                                + "connect-src 'self'; object-src 'none'; base-uri 'none'; frame-ancestors 'none'; form-action 'self'"))
                        .referrerPolicy(referrer -> referrer.policy(
                                org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN)))
                .addFilterBefore(new OriginFilter(settings.origin()), BearerTokenAuthenticationFilter.class)
                .oauth2ResourceServer(oauth -> oauth
                        .bearerTokenResolver(request -> {
                            String path = request.getServletPath();
                            if (PUBLIC_AUTH.contains(path) || !(path.startsWith("/api/") || path.startsWith("/ws/"))) {
                                return null;
                            }
                            var cookie = WebUtils.getCookie(request, "together_access");
                            return cookie == null ? null : cookie.getValue();
                        })
                        .jwt(jwt -> {})
                        .authenticationEntryPoint((req, res, ex) -> res.setStatus(401)))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(PUBLIC_AUTH.toArray(String[]::new)).permitAll()
                        .requestMatchers("/actuator/health", "/error").permitAll()
                        .requestMatchers("/api/**", "/ws/**").authenticated()
                        .anyRequest().permitAll())
                .build();
    }

    private static class OriginFilter extends OncePerRequestFilter {
        private final String origin;
        OriginFilter(String origin) { this.origin = origin; }

        @Override
        protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                throws ServletException, IOException {
            if (request.getServletPath().startsWith("/api/")
                    && !Set.of("GET", "HEAD", "OPTIONS").contains(request.getMethod())
                    && !origin.equals(request.getHeader("Origin"))) {
                response.setStatus(403);
                return;
            }
            chain.doFilter(request, response);
        }
    }
}
