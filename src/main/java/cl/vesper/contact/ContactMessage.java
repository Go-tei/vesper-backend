package cl.vesper.contact;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "contact_messages")
class ContactMessage {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(nullable = false, length = 254)
    private String email;

    @Column(nullable = false, length = 100)
    private String subject;

    @Column(nullable = false, length = 2000)
    private String message;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ContactStatus status;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    protected ContactMessage() {
    }

    ContactMessage(ContactRequest request) {
        name = request.name();
        email = request.email();
        subject = request.subject();
        message = request.message();
        status = ContactStatus.NEW;
        createdAt = Instant.now();
    }

    ContactReceipt receipt() {
        return new ContactReceipt(id, status, createdAt);
    }

    ContactView view() {
        return new ContactView(id, name, email, subject, message, status, createdAt);
    }

    void updateStatus(ContactStatus status) {
        this.status = status;
    }
}
