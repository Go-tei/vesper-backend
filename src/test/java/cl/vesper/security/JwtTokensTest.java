package cl.vesper.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.JwtException;

class JwtTokensTest {
    private final String testSecret = UUID.randomUUID().toString();
    private final JwtTokens tokens = new JwtTokens(testSecret, "vesper-test", Duration.ofMinutes(10));

    @Test
    void decodesSignedIdentity() {
        UUID session = UUID.randomUUID();
        String raw = tokens.issue(45, "CUSTOMER", session, Instant.now());

        assertThat(tokens.decode(raw)).isEqualTo(new JwtTokens.TokenIdentity(45, session));
    }

    @Test
    void rejectsTokensFromAnotherIssuerOrWithAnotherSignature() {
        var otherIssuer = new JwtTokens(testSecret, "another-test-issuer", Duration.ofMinutes(10));
        var otherSignature = new JwtTokens(UUID.randomUUID().toString(), "vesper-test", Duration.ofMinutes(10));
        var now = Instant.now();
        UUID session = UUID.randomUUID();

        assertThatThrownBy(() -> tokens.decode(otherIssuer.issue(45, "CUSTOMER", session, now)))
                .isInstanceOf(JwtException.class);
        assertThatThrownBy(() -> tokens.decode(otherSignature.issue(45, "CUSTOMER", session, now)))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void rejectsAnExpiredJwtAndMalformedText() {
        UUID session = UUID.randomUUID();
        String expired = tokens.issue(45, "CUSTOMER", session, Instant.now().minusSeconds(601));

        assertThatThrownBy(() -> tokens.decode(expired)).isInstanceOf(JwtException.class);
        assertThatThrownBy(() -> tokens.decode("invalid-token")).isInstanceOf(JwtException.class);
    }
}
