package cl.vesper.commerce;

import cl.vesper.commerce.CommerceModels.CustomerView;
import cl.vesper.commerce.CommerceModels.DeliveryMethod;
import cl.vesper.commerce.CommerceModels.OrderStatus;
import cl.vesper.commerce.CommerceModels.OrderView;
import cl.vesper.commerce.CommerceModels.PaymentStatus;
import cl.vesper.exception.ApiException;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.BatchSize;

@Entity
@Table(name = "orders")
public class ShopOrder {
    @Id
    private UUID id;

    @Column(name = "user_id")
    private Long userId;

    @Column(name = "receipt_token_hash", length = 64)
    private String receiptTokenHash;

    @Column(name = "customer_name", length = 100, nullable = false)
    private String customerName;

    @Column(name = "customer_email", length = 150, nullable = false)
    private String customerEmail;

    @Column(name = "customer_phone", length = 20, nullable = false)
    private String customerPhone;

    @Enumerated(EnumType.STRING)
    @Column(name = "delivery_method", length = 12, nullable = false)
    private DeliveryMethod deliveryMethod;

    @Column(name = "delivery_address", length = 200)
    private String deliveryAddress;

    @Column(name = "delivery_commune", length = 200)
    private String deliveryCommune;

    @Column(name = "delivery_region", length = 200)
    private String deliveryRegion;

    @Column(precision = 14, scale = 0, nullable = false)
    private BigDecimal subtotal;

    @Column(name = "shipping_cost", precision = 14, scale = 0, nullable = false)
    private BigDecimal shippingCost;

    @Column(precision = 14, scale = 0, nullable = false)
    private BigDecimal total;

    @Enumerated(EnumType.STRING)
    @Column(length = 16, nullable = false)
    private OrderStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_status", length = 12, nullable = false)
    private PaymentStatus paymentStatus;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @OneToMany(mappedBy = "order", cascade = CascadeType.PERSIST)
    @OrderBy("id")
    @BatchSize(size = 30)
    private List<OrderItem> items = new ArrayList<>();

    protected ShopOrder() {}

    ShopOrder(UUID id, Long userId, String receiptTokenHash, CustomerView customer, BigDecimal subtotal,
            BigDecimal shippingCost, Instant createdAt) {
        this.id = id;
        this.userId = userId;
        this.receiptTokenHash = receiptTokenHash;
        this.customerName = customer.name();
        this.customerEmail = customer.email();
        this.customerPhone = customer.phone();
        this.deliveryMethod = customer.deliveryMethod();
        this.deliveryAddress = customer.address();
        this.deliveryCommune = customer.commune();
        this.deliveryRegion = customer.region();
        this.subtotal = subtotal;
        this.shippingCost = shippingCost;
        this.total = subtotal.add(shippingCost);
        this.status = OrderStatus.CONFIRMED;
        this.paymentStatus = PaymentStatus.APPROVED;
        this.createdAt = createdAt;
    }

    UUID getId() {
        return id;
    }

    Long getUserId() {
        return userId;
    }

    String getReceiptTokenHash() {
        return receiptTokenHash;
    }

    void addItem(long productId, String productName, BigDecimal unitPrice, int quantity) {
        items.add(new OrderItem(this, productId, productName, unitPrice, quantity));
    }

    void advanceTo(OrderStatus requested) {
        if (status == requested) return;
        OrderStatus next = switch (status) {
            case CONFIRMED -> OrderStatus.PROCESSING;
            case PROCESSING -> deliveryMethod == DeliveryMethod.PICKUP ? OrderStatus.READY : OrderStatus.SHIPPED;
            case READY, SHIPPED -> OrderStatus.DELIVERED;
            case DELIVERED -> null;
        };
        if (requested != next) {
            throw ApiException.conflict("El cambio de estado no corresponde a la etapa de entrega actual.");
        }
        status = requested;
    }

    OrderView toView() {
        var customer = new CustomerView(customerName, customerEmail, customerPhone, deliveryMethod,
                deliveryAddress, deliveryCommune, deliveryRegion);
        return new OrderView(id, userId, createdAt, customer, items.stream().map(OrderItem::toView).toList(),
                subtotal, shippingCost, total, status, paymentStatus);
    }
}
