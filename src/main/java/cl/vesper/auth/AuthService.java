package cl.vesper.auth;

import cl.vesper.auth.AuthDtos.SessionResponse;
import cl.vesper.exception.ApiException;
import cl.vesper.security.AuthPrincipal;
import cl.vesper.security.JwtTokens;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {
    private final UserRepository users;
    private final UserService userService;
    private final RefreshTokenRepository tokens;
    private final JwtTokens jwt;
    private final PasswordEncoder passwords;
    private final Duration refreshTtl;
    private final String dummyHash;
    private final SecureRandom random = new SecureRandom();

    AuthService(UserRepository users, UserService userService, RefreshTokenRepository tokens, JwtTokens jwt,
                PasswordEncoder passwords, @Value("${app.jwt.refresh-ttl:14d}") Duration refreshTtl) {
        this.users = users;
        this.userService = userService;
        this.tokens = tokens;
        this.jwt = jwt;
        this.passwords = passwords;
        if (refreshTtl.isNegative() || refreshTtl.isZero()) {
            throw new IllegalArgumentException("JWT_REFRESH_TTL debe ser positivo.");
        }
        this.refreshTtl = refreshTtl;
        this.dummyHash = passwords.encode(UUID.randomUUID().toString());
    }

    @Transactional
    public IssuedSession register(AuthDtos.RegisterRequest request) {
        var user = userService.createAccount(request.name(), request.email(), request.password(),
                RoleName.CUSTOMER, null, true);
        return startSession(user);
    }

    @Transactional
    public IssuedSession login(AuthDtos.LoginRequest request) {
        var user = users.lockByEmail(UserService.normalizeEmail(request.email())).orElse(null);
        boolean correct = UserService.matches(request.password(), user == null ? dummyHash : user.getPasswordHash(),
                passwords);
        if (!correct || user == null || !user.isActive()) {
            throw ApiException.unauthorized("Correo o contraseña incorrectos.");
        }
        return startSession(user);
    }

    @Transactional
    public Optional<IssuedSession> refresh(String rawToken) {
        if (!isRefreshToken(rawToken)) {
            return Optional.empty();
        }
        String hash = hash(rawToken);
        var userId = tokens.findOwnerId(hash);
        if (userId.isEmpty()) {
            return Optional.empty();
        }
        // Lock the account before loading the token state. Rotation, logout and credential changes share this lock.
        var user = users.lockById(userId.get()).orElse(null);
        var token = tokens.findByTokenHash(hash).orElse(null);
        Instant now = Instant.now();
        if (user == null || !user.isActive() || token == null || !token.getExpiresAt().isAfter(now)) {
            return Optional.empty();
        }
        if (token.getRevokedAt() != null) {
            tokens.revokeFamily(token.getFamilyId(), now);
            return Optional.empty();
        }
        token.revoke(now);
        return Optional.of(issue(user, token.getFamilyId(), token.getExpiresAt(), now));
    }

    @Transactional
    public void logout(String rawToken) {
        if (!isRefreshToken(rawToken)) {
            return;
        }
        String hash = hash(rawToken);
        tokens.findOwnerId(hash).flatMap(users::lockById).ifPresent(user ->
                tokens.findByTokenHash(hash).ifPresent(token -> tokens.revokeFamily(token.getFamilyId(), Instant.now())));
    }

    @Transactional(readOnly = true)
    public Optional<AuthPrincipal> principal(JwtTokens.TokenIdentity identity) {
        return users.findEffectiveRole(identity.userId())
                .filter(role -> tokens.existsByUserIdAndFamilyIdAndRevokedAtIsNullAndExpiresAtAfter(
                        identity.userId(), identity.sessionId(), Instant.now()))
                .map(role -> new AuthPrincipal(identity.userId(), role.name(), identity.sessionId()));
    }

    private IssuedSession startSession(UserAccount user) {
        Instant now = Instant.now();
        return issue(user, UUID.randomUUID(), now.plus(refreshTtl), now);
    }

    private IssuedSession issue(UserAccount user, UUID familyId, Instant expiresAt, Instant now) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        tokens.save(new RefreshToken(user, familyId, hash(rawToken), expiresAt, now));
        var view = userService.view(user);
        String accessToken = jwt.issue(user.getId(), view.role().name(), familyId, now);
        return new IssuedSession(new SessionResponse(accessToken, view), rawToken, Duration.between(now, expiresAt));
    }

    private static boolean isRefreshToken(String rawToken) {
        return rawToken != null && rawToken.length() == 43;
    }

    private static String hash(String rawToken) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(rawToken.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 no está disponible.", exception);
        }
    }

    public record IssuedSession(SessionResponse response, String refreshToken, Duration cookieTtl) {
    }
}
