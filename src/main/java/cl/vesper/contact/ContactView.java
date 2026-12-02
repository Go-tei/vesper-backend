package cl.vesper.contact;

import java.time.Instant;

public record ContactView(Long id, String name, String email, String subject, String message,
                          ContactStatus status, Instant createdAt) {
}
