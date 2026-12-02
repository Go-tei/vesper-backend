package cl.vesper.security;

import java.util.UUID;

public record AuthPrincipal(long userId, String role, UUID sessionId) {
}
