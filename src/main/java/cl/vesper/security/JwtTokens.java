package cl.vesper.security;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.stereotype.Component;

@Component
public class JwtTokens {
    private static final String AUDIENCE = "vesper-web-api";

    private final JwtEncoder encoder;
    private final JwtDecoder decoder;
    private final String issuer;
    private final Duration accessTtl;

    public JwtTokens(@Value("${app.jwt.secret}") String secret,
                     @Value("${app.jwt.issuer:vesper}") String issuer,
                     @Value("${app.jwt.access-ttl:10m}") Duration accessTtl) {
        byte[] key = secret.getBytes(StandardCharsets.UTF_8);
        if (key.length < 32) {
            throw new IllegalArgumentException("JWT_SECRET debe tener al menos 32 bytes.");
        }
        var signingKey = new SecretKeySpec(key, "HmacSHA256");
        this.encoder = new NimbusJwtEncoder(new ImmutableSecret<>(signingKey));
        var nimbusDecoder = NimbusJwtDecoder.withSecretKey(signingKey).macAlgorithm(MacAlgorithm.HS256).build();
        nimbusDecoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                new JwtTimestampValidator(Duration.ZERO), new JwtIssuerValidator(issuer)));
        if (accessTtl.isNegative() || accessTtl.isZero()) {
            throw new IllegalArgumentException("JWT_ACCESS_TTL debe ser positivo.");
        }
        this.decoder = nimbusDecoder;
        this.issuer = issuer;
        this.accessTtl = accessTtl;
    }

    public String issue(long userId, String role, UUID sessionId, Instant now) {
        var claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .subject(Long.toString(userId))
                .audience(List.of(AUDIENCE))
                .issuedAt(now)
                .notBefore(now)
                .expiresAt(now.plus(accessTtl))
                .id(UUID.randomUUID().toString())
                .claim("sid", sessionId.toString())
                .claim("role", role)
                .build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }

    public TokenIdentity decode(String token) {
        Jwt jwt = decoder.decode(token);
        try {
            long userId = Long.parseLong(jwt.getSubject());
            UUID sessionId = UUID.fromString(jwt.getClaimAsString("sid"));
            String role = jwt.getClaimAsString("role");
            if (userId < 1 || jwt.getExpiresAt() == null || jwt.getIssuedAt() == null
                    || jwt.getNotBefore() == null || jwt.getId() == null || jwt.getAudience() == null
                    || !jwt.getAudience().contains(AUDIENCE)
                    || !("ADMIN".equals(role) || "CUSTOMER".equals(role))) {
                throw new IllegalArgumentException("Claims JWT inválidos.");
            }
            return new TokenIdentity(userId, sessionId);
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw new JwtException("Token de acceso inválido.", exception);
        }
    }

    public record TokenIdentity(long userId, UUID sessionId) {
    }
}
