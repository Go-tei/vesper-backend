package cl.vesper.commerce;

import cl.vesper.catalog.Product;
import cl.vesper.catalog.ProductRepository;
import cl.vesper.commerce.CommerceModels.CheckoutRequest;
import cl.vesper.commerce.CommerceModels.CheckoutResult;
import cl.vesper.commerce.CommerceModels.CustomerView;
import cl.vesper.commerce.CommerceModels.DeliveryMethod;
import cl.vesper.commerce.CommerceModels.LineRequest;
import cl.vesper.commerce.CommerceModels.OrderStatus;
import cl.vesper.commerce.CommerceModels.OrderView;
import cl.vesper.commerce.CommerceModels.PaymentStatus;
import cl.vesper.exception.ApiException;
import cl.vesper.security.AuthPrincipal;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderService {
    private static final BigDecimal SHIPPING_COST = BigDecimal.valueOf(3990);
    private static final long CHECKOUT_LOCK_NAMESPACE = 0x5645535045524F52L;

    private final CartService carts;
    private final ProductRepository products;
    private final OrderRepository orders;
    private final PaymentRepository payments;
    private final EntityManager entities;
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final GuestReceipts receipts;

    public OrderService(CartService carts, ProductRepository products, OrderRepository orders,
            PaymentRepository payments, EntityManager entities, JdbcTemplate jdbc, ObjectMapper json, GuestReceipts receipts) {
        this.carts = carts;
        this.products = products;
        this.orders = orders;
        this.payments = payments;
        this.entities = entities;
        this.jdbc = jdbc;
        this.json = json;
        this.receipts = receipts;
    }

    @Transactional
    public CheckoutResult checkout(AuthPrincipal principal, UUID idempotencyKey, CheckoutRequest request) {
        if (idempotencyKey.version() != 4 || idempotencyKey.variant() != 2) {
            throw ApiException.badRequest("Usa un UUID aleatorio en el encabezado Idempotency-Key.");
        }
        Long userId = principal == null ? null : principal.userId();
        TreeMap<Long, Integer> requested = guestItems(userId, request.items());
        CustomerView customer = customer(request);
        String requestHash = requestHash(customer, request.paymentOutcome(), requested);

        // A duplicate request waits for the transaction that owns the key, even before it creates a payment.
        long lockKey = idempotencyKey.getMostSignificantBits() ^ idempotencyKey.getLeastSignificantBits()
                ^ CHECKOUT_LOCK_NAMESPACE;
        jdbc.query("SELECT pg_advisory_xact_lock(?)", (result, row) -> row, lockKey);
        var previous = payments.findByIdempotencyKey(idempotencyKey);
        if (previous.isPresent()) {
            return replay(previous.get(), userId, requestHash, idempotencyKey);
        }

        // Orders for the same user serialize on the cart; orders sharing stock lock products by ascending ID.
        Cart cart = userId == null ? null : carts.lock(userId);
        Map<Long, Integer> quantities = cart == null ? requested : quantities(cart.getItems().stream()
                .map(item -> new LineRequest(item.getProductId(), item.getQuantity())).toList());
        if (quantities.isEmpty()) {
            throw ApiException.badRequest("Agrega productos al carrito antes de comprar.");
        }

        List<Product> lockedProducts = products.findAllByIdForUpdate(quantities.keySet());
        if (lockedProducts.size() != quantities.size()) {
            throw ApiException.conflict("Hay productos sin disponibilidad en el carrito.");
        }

        BigDecimal subtotal = BigDecimal.ZERO;
        for (Product product : lockedProducts) {
            int quantity = quantities.get(product.getId());
            CartService.checkStock(product, quantity);
            subtotal = subtotal.add(product.effectivePrice().multiply(BigDecimal.valueOf(quantity)));
        }
        BigDecimal shipping = customer.deliveryMethod() == DeliveryMethod.SHIPPING ? SHIPPING_COST : BigDecimal.ZERO;
        BigDecimal total = subtotal.add(shipping);
        Instant now = Instant.now();

        if (request.paymentOutcome() == PaymentStatus.REJECTED) {
            payments.save(new Payment(null, total, PaymentStatus.REJECTED, idempotencyKey, requestHash, userId, now));
            return new CheckoutResult(PaymentStatus.REJECTED, null, null);
        }

        UUID orderId = UUID.randomUUID();
        String token = userId == null ? receipts.token(orderId, idempotencyKey) : null;
        var order = new ShopOrder(orderId, userId, token == null ? null : receipts.hash(token),
                customer, subtotal, shipping, now);
        for (Product product : lockedProducts) {
            int quantity = quantities.get(product.getId());
            order.addItem(product.getId(), product.getName(), product.effectivePrice(), quantity);
            product.decreaseStock(quantity);
        }
        entities.persist(order);
        payments.save(new Payment(order, total, PaymentStatus.APPROVED, idempotencyKey, requestHash, userId, now));
        if (cart != null) cart.clear();
        return new CheckoutResult(PaymentStatus.APPROVED, order.toView(), token);
    }

    @Transactional(readOnly = true)
    public OrderView find(UUID id, AuthPrincipal principal, String token) {
        ShopOrder order = orders.findById(id).orElseThrow(OrderService::notFound);
        boolean admin = principal != null && principal.role().equals("ADMIN");
        boolean owner = principal != null && Objects.equals(order.getUserId(), principal.userId());
        boolean guest = order.getUserId() == null && receipts.matches(token, order.getReceiptTokenHash());
        if (!admin && !owner && !guest) throw notFound();
        return order.toView();
    }

    @Transactional(readOnly = true)
    public List<OrderView> history(long userId) {
        return orders.findByUserIdOrderByCreatedAtDescIdDesc(userId).stream().map(ShopOrder::toView).toList();
    }

    @Transactional(readOnly = true)
    public List<OrderView> list() {
        return orders.findAllByOrderByCreatedAtDescIdDesc().stream().map(ShopOrder::toView).toList();
    }

    @Transactional
    public OrderView changeStatus(UUID id, OrderStatus status) {
        ShopOrder order = orders.findByIdForUpdate(id).orElseThrow(OrderService::notFound);
        order.advanceTo(status);
        return order.toView();
    }

    private CheckoutResult replay(Payment previous, Long userId, String requestHash, UUID key) {
        if (!Objects.equals(previous.getUserId(), userId) || !previous.getRequestHash().equals(requestHash)) {
            throw ApiException.conflict("La clave de compra ya está asociada a otra solicitud.");
        }
        ShopOrder order = previous.getOrder();
        if (order == null) return new CheckoutResult(PaymentStatus.REJECTED, null, null);
        String token = userId == null ? receipts.token(order.getId(), key) : null;
        if (token != null && !receipts.matches(token, order.getReceiptTokenHash())) {
            token = null;
        }
        return new CheckoutResult(previous.getStatus(), order.toView(), token);
    }

    private static TreeMap<Long, Integer> guestItems(Long userId, List<LineRequest> items) {
        if (userId != null && items != null && !items.isEmpty()) {
            throw ApiException.badRequest("La compra de una cuenta usa su carrito guardado.");
        }
        if (userId == null && (items == null || items.isEmpty())) {
            throw ApiException.badRequest("Agrega productos al carrito antes de comprar.");
        }
        return quantities(items == null ? List.of() : items);
    }

    private static TreeMap<Long, Integer> quantities(List<LineRequest> items) {
        var quantities = new TreeMap<Long, Integer>();
        for (LineRequest item : items) {
            if (quantities.putIfAbsent(item.productId(), item.quantity()) != null) {
                throw ApiException.badRequest("El carrito incluye productos duplicados.");
            }
        }
        return quantities;
    }

    private static CustomerView customer(CheckoutRequest request) {
        String name = request.name().strip();
        String phone = request.phone().strip();
        int digits = phone.replaceAll("[^0-9]", "").length();
        if (name.length() < 3 || digits < 8 || digits > 15) {
            throw ApiException.badRequest("Revisa el nombre y el teléfono. El teléfono admite de 8 a 15 dígitos.");
        }
        String email = request.email().toLowerCase(Locale.ROOT);
        if (request.deliveryMethod() == DeliveryMethod.SHIPPING) {
            return new CustomerView(name, email, phone, request.deliveryMethod(),
                    required(request.address(), 5), required(request.commune(), 2), required(request.region(), 2));
        }
        return new CustomerView(name, email, phone, request.deliveryMethod(), null, null, null);
    }

    private static String required(String value, int minimum) {
        if (value == null || value.strip().length() < minimum) {
            throw ApiException.badRequest("Completa la dirección, comuna y región para el despacho.");
        }
        return value.strip();
    }

    private String requestHash(CustomerView customer, PaymentStatus outcome, Map<Long, Integer> items) {
        try {
            return GuestReceipts.sha256(json.writeValueAsBytes(new CheckoutIntent(customer, outcome, items)));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("No se pudo verificar la solicitud de compra.", e);
        }
    }

    private static ApiException notFound() {
        return ApiException.notFound("Pedido no encontrado.");
    }

    private record CheckoutIntent(CustomerView customer, PaymentStatus paymentOutcome, Map<Long, Integer> items) {}
}
