package cl.vesper.auth;

import static cl.vesper.security.SecurityConfig.CSRF_HEADER;

import cl.vesper.auth.AuthDtos.LoginRequest;
import cl.vesper.auth.AuthDtos.RegisterRequest;
import cl.vesper.auth.AuthDtos.SessionResponse;
import cl.vesper.auth.AuthDtos.UserView;
import cl.vesper.exception.ApiError;
import cl.vesper.security.AuthPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private static final String COOKIE = "vesper_refresh";

    private final AuthService auth;
    private final UserService users;
    private final boolean secureCookie;

    public AuthController(AuthService auth, UserService users,
                          @Value("${app.cookie.secure:true}") boolean secureCookie) {
        this.auth = auth;
        this.users = users;
        this.secureCookie = secureCookie;
    }

    @PostMapping("/register")
    @Operation(summary = "Registra un cliente y abre su sesión")
    @ApiResponse(responseCode = "201", description = "Cuenta cliente creada y sesión abierta.",
            content = @Content(schema = @Schema(implementation = SessionResponse.class)))
    @ApiResponse(responseCode = "409", description = "Ya existe una cuenta con este correo.",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    @Parameter(name = CSRF_HEADER, in = ParameterIn.HEADER, required = true, schema = @Schema(example = "1"))
    public ResponseEntity<SessionResponse> register(@Valid @RequestBody RegisterRequest request,
                                                    @CookieValue(name = COOKIE, required = false) String previous) {
        var issued = auth.register(request);
        auth.logout(previous);
        return session(HttpStatus.CREATED, issued);
    }

    @PostMapping("/login")
    @Operation(summary = "Inicia sesión con correo y contraseña")
    @ApiResponse(responseCode = "200", description = "Sesión iniciada.",
            content = @Content(schema = @Schema(implementation = SessionResponse.class)))
    @ApiResponse(responseCode = "401", description = "Credenciales incorrectas o cuenta inactiva.",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    @Parameter(name = CSRF_HEADER, in = ParameterIn.HEADER, required = true, schema = @Schema(example = "1"))
    public ResponseEntity<SessionResponse> login(@Valid @RequestBody LoginRequest request,
                                                 @CookieValue(name = COOKIE, required = false) String previous) {
        var issued = auth.login(request);
        auth.logout(previous);
        return session(HttpStatus.OK, issued);
    }

    @PostMapping("/refresh")
    @Operation(summary = "Renueva la sesión y rota su cookie HttpOnly")
    @ApiResponse(responseCode = "200", description = "Sesión renovada.",
            content = @Content(schema = @Schema(implementation = SessionResponse.class)))
    @ApiResponse(responseCode = "401", description = "La sesión expiró, fue revocada o falta la cookie.",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    @Parameter(name = CSRF_HEADER, in = ParameterIn.HEADER, required = true, schema = @Schema(example = "1"))
    public ResponseEntity<?> refresh(@CookieValue(name = COOKIE, required = false) String rawToken) {
        return auth.refresh(rawToken)
                .<ResponseEntity<?>>map(issued -> session(HttpStatus.OK, issued))
                .orElseGet(() -> {
                    var response = ResponseEntity.status(HttpStatus.UNAUTHORIZED).header(HttpHeaders.CACHE_CONTROL, "no-store");
                    if (rawToken != null) {
                        response.header(HttpHeaders.SET_COOKIE, cookie("", Duration.ZERO).toString());
                    }
                    return response.body(ApiError.from(HttpStatus.UNAUTHORIZED,
                            "La sesión expiró. Inicia sesión de nuevo."));
                });
    }

    @PostMapping("/logout")
    @Operation(summary = "Revoca la sesión y elimina la cookie")
    @ApiResponse(responseCode = "204", description = "Sesión cerrada.", content = @Content)
    @Parameter(name = CSRF_HEADER, in = ParameterIn.HEADER, required = true, schema = @Schema(example = "1"))
    public ResponseEntity<Void> logout(@CookieValue(name = COOKIE, required = false) String rawToken) {
        auth.logout(rawToken);
        return ResponseEntity.noContent()
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .header(HttpHeaders.SET_COOKIE, cookie("", Duration.ZERO).toString()).build();
    }

    @GetMapping("/me")
    @Operation(summary = "Devuelve la cuenta autenticada", security = @SecurityRequirement(name = "bearerAuth"))
    public UserView me(@Parameter(hidden = true) @AuthenticationPrincipal AuthPrincipal principal) {
        return users.find(principal.userId());
    }

    private ResponseEntity<SessionResponse> session(HttpStatus status, AuthService.IssuedSession issued) {
        return ResponseEntity.status(status)
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .header(HttpHeaders.SET_COOKIE, cookie(issued.refreshToken(), issued.cookieTtl()).toString())
                .body(issued.response());
    }

    private ResponseCookie cookie(String token, Duration lifetime) {
        return ResponseCookie.from(COOKIE, token)
                .httpOnly(true)
                .secure(secureCookie)
                .sameSite("Lax")
                .path("/api/auth")
                .maxAge(lifetime)
                .build();
    }
}
