package cl.vesper.commerce;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import cl.vesper.commerce.CommerceModels.CustomerView;
import cl.vesper.commerce.CommerceModels.DeliveryMethod;
import cl.vesper.commerce.CommerceModels.OrderStatus;
import cl.vesper.exception.ApiException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ShopOrderTest {
    @Test
    void pickupTransitionsAreOrderedAndRepeatable() {
        ShopOrder order = order(DeliveryMethod.PICKUP);
        assertThatThrownBy(() -> order.advanceTo(OrderStatus.DELIVERED)).isInstanceOf(ApiException.class);
        order.advanceTo(OrderStatus.PROCESSING);
        assertThatThrownBy(() -> order.advanceTo(OrderStatus.SHIPPED)).isInstanceOf(ApiException.class);
        order.advanceTo(OrderStatus.READY);
        order.advanceTo(OrderStatus.READY);
        order.advanceTo(OrderStatus.DELIVERED);
        assertThat(order.toView().status()).isEqualTo(OrderStatus.DELIVERED);
    }

    @Test
    void shippingUsesItsOwnFulfillmentStatuses() {
        ShopOrder order = order(DeliveryMethod.SHIPPING);
        order.advanceTo(OrderStatus.PROCESSING);
        assertThatThrownBy(() -> order.advanceTo(OrderStatus.READY)).isInstanceOf(ApiException.class);
        order.advanceTo(OrderStatus.SHIPPED);
        order.advanceTo(OrderStatus.DELIVERED);
        assertThat(order.toView().status()).isEqualTo(OrderStatus.DELIVERED);
    }

    @Test
    void receiptTokenIsBoundToTheOrderAndVerifiedAgainstItsHash() {
        var receipts = new GuestReceipts("test-receipt-key-that-is-long-enough", "");
        UUID orderId = UUID.randomUUID();
        UUID idempotencyKey = UUID.randomUUID();
        String token = receipts.token(orderId, idempotencyKey);
        String hash = receipts.hash(token);
        assertThat(receipts.token(orderId, idempotencyKey)).isEqualTo(token);
        assertThat(receipts.matches(token, hash)).isTrue();
        assertThat(receipts.matches(receipts.token(UUID.randomUUID(), idempotencyKey), hash)).isFalse();
        assertThat(receipts.matches(receipts.token(orderId, UUID.randomUUID()), hash)).isFalse();
        assertThat(receipts.matches(null, hash)).isFalse();
    }

    private static ShopOrder order(DeliveryMethod method) {
        return new ShopOrder(UUID.randomUUID(), 1L, null,
                new CustomerView("Cliente de prueba", "cliente@example.com", "+56912345678", method, null, null, null),
                BigDecimal.valueOf(8990), BigDecimal.ZERO, Instant.now());
    }
}
