package cl.vesper.commerce;

import cl.vesper.commerce.CommerceModels.PaymentStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "payments")
public class Payment {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "order_id", unique = true)
    private ShopOrder order;

    @Column(precision = 14, scale = 0, nullable = false)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(length = 12, nullable = false)
    private PaymentStatus status;

    @Column(name = "payment_method", length = 20, nullable = false)
    private String paymentMethod;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "idempotency_key", nullable = false, unique = true)
    private UUID idempotencyKey;

    @Column(name = "request_hash", length = 64, nullable = false)
    private String requestHash;

    @Column(name = "user_id")
    private Long userId;

    protected Payment() {}

    Payment(ShopOrder order, BigDecimal amount, PaymentStatus status, UUID idempotencyKey,
            String requestHash, Long userId, Instant createdAt) {
        this.order = order;
        this.amount = amount;
        this.status = status;
        this.paymentMethod = "SIMULATED";
        this.idempotencyKey = idempotencyKey;
        this.requestHash = requestHash;
        this.userId = userId;
        this.createdAt = createdAt;
    }

    ShopOrder getOrder() {
        return order;
    }

    PaymentStatus getStatus() {
        return status;
    }

    String getRequestHash() {
        return requestHash;
    }

    Long getUserId() {
        return userId;
    }
}
