package cl.vesper.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import cl.vesper.exception.ApiException;
import cl.vesper.security.JwtTokens;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

class AuthServiceTest {
    private final UserRepository users = mock(UserRepository.class);
    private final UserService userService = mock(UserService.class);
    private final RefreshTokenRepository tokens = mock(RefreshTokenRepository.class);
    private final JwtTokens jwt = mock(JwtTokens.class);
    private final PasswordEncoder passwords = mock(PasswordEncoder.class);
    private AuthService auth;

    @BeforeEach
    void configure() {
        when(passwords.encode(anyString())).thenReturn("dummy-hash");
        auth = new AuthService(users, userService, tokens, jwt, passwords, Duration.ofDays(14));
    }

    @Test
    void comparesWithDummyHashForAnUnknownEmail() {
        when(users.lockByEmail("missing@example.test")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> auth.login(new AuthDtos.LoginRequest("Missing@example.test", "example-password")))
                .isInstanceOf(ApiException.class)
                .hasMessage("Correo o contraseña incorrectos.");

        verify(passwords).matches("example-password", "dummy-hash");
        verifyNoInteractions(tokens, jwt);
    }

    @Test
    void usesEffectiveDatabaseRoleForAnActiveSession() {
        UUID family = UUID.randomUUID();
        when(users.findEffectiveRole(42)).thenReturn(Optional.of(RoleName.CUSTOMER));
        when(tokens.existsByUserIdAndFamilyIdAndRevokedAtIsNullAndExpiresAtAfter(
                eq(42L), eq(family), org.mockito.ArgumentMatchers.any(Instant.class))).thenReturn(true);

        var principal = auth.principal(new JwtTokens.TokenIdentity(42, family));

        assertThat(principal).hasValueSatisfying(identity -> {
            assertThat(identity.role()).isEqualTo("CUSTOMER");
            assertThat(identity.userId()).isEqualTo(42);
        });
    }
}
