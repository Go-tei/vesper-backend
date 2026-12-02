package cl.vesper.contact;

import java.time.Instant;

public record ContactReceipt(Long id, ContactStatus status, Instant createdAt) {
}
