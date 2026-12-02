package cl.vesper.security;

import cl.vesper.auth.AuthService;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsUtils;
import org.springframework.web.filter.OncePerRequestFilter;

final class SecurityRequestFilter extends OncePerRequestFilter {
    private final AuthService auth;
    private final JwtTokens jwt;
    private final ObjectMapper json;
    private final CorsConfiguration cors;

    SecurityRequestFilter(AuthService auth, JwtTokens jwt, ObjectMapper json, CorsConfiguration cors) {
        this.auth = auth;
        this.jwt = jwt;
        this.json = json;
        this.cors = cors;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        if ("POST".equals(request.getMethod()) && Arrays.asList(SecurityConfig.COOKIE_ENDPOINTS).contains(path)) {
            String origin = request.getHeader(HttpHeaders.ORIGIN);
            if (!"1".equals(request.getHeader(SecurityConfig.CSRF_HEADER))
                    || (CorsUtils.isCorsRequest(request) && cors.checkOrigin(origin) == null)) {
                SecurityConfig.writeError(json, response, HttpStatus.FORBIDDEN, "El origen o encabezado de sesión no es válido.");
                return;
            }
            chain.doFilter(request, response);
            return;
        }
        String authorization = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (authorization != null) {
            var principal = authenticate(authorization);
            if (principal == null) {
                SecurityConfig.writeError(json, response, HttpStatus.UNAUTHORIZED, "La sesión de acceso expiró o no es válida.");
                return;
            }
            var authentication = UsernamePasswordAuthenticationToken.authenticated(principal, null,
                    List.of(new SimpleGrantedAuthority("ROLE_" + principal.role())));
            SecurityContextHolder.getContext().setAuthentication(authentication);
        }
        chain.doFilter(request, response);
    }

    private AuthPrincipal authenticate(String authorization) {
        if (!authorization.regionMatches(true, 0, "Bearer ", 0, 7)) {
            return null;
        }
        try {
            return auth.principal(jwt.decode(authorization.substring(7))).orElse(null);
        } catch (JwtException | IllegalArgumentException exception) {
            return null;
        }
    }
}
