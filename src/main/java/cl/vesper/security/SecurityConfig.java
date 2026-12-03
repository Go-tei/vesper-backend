package cl.vesper.security;

import cl.vesper.auth.AuthService;
import cl.vesper.exception.ApiError;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {
    public static final String CSRF_HEADER = "X-Vesper-CSRF";
    static final String[] COOKIE_ENDPOINTS = {
        "/api/auth/register", "/api/auth/login", "/api/auth/refresh", "/api/auth/logout"
    };

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, AuthService auth, JwtTokens jwt,
                                            ObjectMapper json,
                                            @Value("${app.cors.allowed-origins:}") String originList) throws Exception {
        var cors = corsConfiguration(originList);
        return http
                .cors(config -> config.configurationSource(corsSource(cors)))
                // Only these four POSTs use a cookie. The filter below checks their origin and custom header.
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(config -> config.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .headers(headers -> headers.cacheControl(Customizer.withDefaults()))
                .exceptionHandling(config -> config
                        .authenticationEntryPoint((request, response, error) -> writeError(json, response,
                                HttpStatus.UNAUTHORIZED, "Inicia sesión para acceder."))
                        .accessDeniedHandler((request, response, error) -> writeError(json, response,
                                HttpStatus.FORBIDDEN, "No tienes permiso para realizar esta operación.")))
                .authorizeHttpRequests(rules -> rules
                        .requestMatchers(HttpMethod.POST, COOKIE_ENDPOINTS).permitAll()
                        .requestMatchers(HttpMethod.GET, "/actuator/health", "/swagger-ui.html", "/swagger-ui/**",
                                "/v3/api-docs", "/v3/api-docs/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/products", "/api/products/*",
                                "/api/categories", "/api/categories/*",
                                "/api/shipping/starken/cities", "/api/shipping/starken/branches").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/contact", "/api/orders",
                                "/api/shipping/starken/quote").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/orders/me").authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/orders/*").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/auth/me", "/api/users/me").authenticated()
                        .requestMatchers(HttpMethod.PUT, "/api/users/me").authenticated()
                        .requestMatchers("/api/cart", "/api/cart/**").authenticated()
                        .requestMatchers("/api/users", "/api/users/**", "/api/admin/**",
                                "/api/products", "/api/products/**", "/api/categories", "/api/categories/**").hasRole("ADMIN")
                        .anyRequest().denyAll())
                .addFilterBefore(new SecurityRequestFilter(auth, jwt, json, cors), AnonymousAuthenticationFilter.class)
                .build();
    }

    static void writeError(ObjectMapper json, HttpServletResponse response, HttpStatus status, String message)
            throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        if (status == HttpStatus.UNAUTHORIZED) {
            response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
        }
        json.writeValue(response.getOutputStream(), ApiError.from(status, message));
    }

    private static CorsConfiguration corsConfiguration(String originList) {
        var config = new CorsConfiguration();
        var origins = Arrays.stream(originList.split(",")).map(String::strip).filter(value -> !value.isEmpty()).toList();
        if (origins.stream().anyMatch(origin -> !origin.matches("https?://[^/?#*\\s]+"))) {
            throw new IllegalArgumentException("CORS_ALLOWED_ORIGINS debe contener orígenes HTTP(S) exactos.");
        }
        config.setAllowedOrigins(origins);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Accept", "Content-Type", "Authorization", CSRF_HEADER,
                "Idempotency-Key", "X-Receipt-Token"));
        config.setExposedHeaders(List.of("Location"));
        config.setAllowCredentials(true);
        config.setMaxAge(600L);
        return config;
    }

    private static UrlBasedCorsConfigurationSource corsSource(CorsConfiguration cors) {
        var source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", cors);
        return source;
    }
}
