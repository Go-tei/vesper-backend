package cl.vesper.commerce;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import cl.vesper.commerce.CommerceModels.CheckoutRequest;
import cl.vesper.commerce.CommerceModels.CheckoutResult;
import cl.vesper.commerce.CommerceModels.DeliveryMethod;
import cl.vesper.commerce.CommerceModels.LineRequest;
import cl.vesper.commerce.CommerceModels.PaymentStatus;
import cl.vesper.exception.ApiException;
import cl.vesper.security.AuthPrincipal;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {
    "app.jwt.secret=vesper-commerce-integration-test-signing-key",
    "app.admin.email=",
    "app.admin.password="
})
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "VESPER_TEST_DB_URL", matches = ".+")
class CommerceIntegrationTest {
    @Autowired private OrderService orders;
    @Autowired private CartService carts;
    @Autowired private ReportService reports;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;

    private final List<UUID> keys = new ArrayList<>();
    private final List<Long> productIds = new ArrayList<>();
    private final List<Long> userIds = new ArrayList<>();
    private final List<Long> categoryIds = new ArrayList<>();

    @DynamicPropertySource
    static void useIndependentDatabase(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("VESPER_TEST_DB_URL"));
        registry.add("spring.datasource.username", () -> System.getenv("VESPER_TEST_DB_USER"));
        registry.add("spring.datasource.password", () -> System.getenv("VESPER_TEST_DB_PASSWORD"));
    }

    @AfterEach
    void removeOnlyFixturesCreatedByThisTest() {
        for (UUID key : keys) jdbc.update("DELETE FROM payments WHERE idempotency_key = ?", key);
        for (long userId : userIds) jdbc.update("DELETE FROM carts WHERE user_id = ?", userId);
        for (long productId : productIds) {
            jdbc.update("DELETE FROM orders WHERE id IN (SELECT order_id FROM order_items WHERE product_id = ?)",
                    productId);
            jdbc.update("DELETE FROM products WHERE id = ?", productId);
        }
        for (long userId : userIds) jdbc.update("DELETE FROM users WHERE id = ?", userId);
        for (long categoryId : categoryIds) jdbc.update("DELETE FROM categories WHERE id = ?", categoryId);
    }

    @Test
    void checkoutIgnoresForgedPriceAndProtectsTheGuestReceipt() throws Exception {
        long productId = product(3);
        UUID key = key();
        String body = """
                {
                    "name": "Cliente de prueba",
                    "email": "comprador@example.com",
                    "phone": "+56912345678",
                    "deliveryMethod": "SHIPPING",
                    "address": "Calle Prueba 123",
                    "commune": "Santiago",
                    "region": "Metropolitana",
                    "paymentOutcome": "APPROVED",
                    "items": [{"productId": %d, "quantity": 2, "unitPrice": 1}],
                    "total": 1
                }
                """.formatted(productId);
        String response = mvc.perform(post("/api/orders").header("Idempotency-Key", key.toString())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(header().string("Set-Cookie", containsString("HttpOnly")))
                .andExpect(header().string("Set-Cookie", containsString("SameSite=Lax")))
                .andExpect(header().string("Set-Cookie", containsString("Max-Age=86400")))
                .andExpect(jsonPath("$.paymentStatus").value("APPROVED"))
                .andExpect(jsonPath("$.order.items[0].unitPrice").value(9000))
                .andExpect(jsonPath("$.order.subtotal").value(18000))
                .andExpect(jsonPath("$.order.shippingCost").value(3990))
                .andExpect(jsonPath("$.order.total").value(21990))
                .andReturn().getResponse().getContentAsString();

        var result = json.readTree(response);
        String id = result.path("order").path("id").asText();
        String token = result.path("receiptToken").asText();
        mvc.perform(get("/api/orders/{id}", id)).andExpect(status().isNotFound());
        mvc.perform(get("/api/orders/{id}", id).header("X-Receipt-Token", "wrong-token"))
                .andExpect(status().isNotFound());
        jdbc.update("UPDATE products SET name = 'Nombre modificado después de la compra' WHERE id = ?", productId);
        mvc.perform(get("/api/orders/{id}", id).header("X-Receipt-Token", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].productName").value("Producto de prueba"));
        mvc.perform(get("/api/orders/{id}", id).cookie(new Cookie("vesper_receipt", token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id));
        assertThat(stock(productId)).isEqualTo(1);
        assertThat(reports.sales().topProducts()).anySatisfy(line -> {
            assertThat(line.productId()).isEqualTo(productId);
            assertThat(line.unitsSold()).isEqualTo(2);
            assertThat(line.totalSales()).isEqualByComparingTo("18000");
        });
    }

    @Test
    void rejectedPaymentRetainsCartAndSuccessfulRetryUsesItOnce() {
        long productId = product(2);
        AuthPrincipal owner = customer();
        AuthPrincipal other = customer();
        carts.merge(owner.userId(), List.of(new LineRequest(productId, 1)));
        carts.merge(owner.userId(), List.of(new LineRequest(productId, 1)));
        assertThat(carts.get(owner.userId()).count()).isEqualTo(1);
        assertThat(carts.get(other.userId()).count()).isZero();
        long approvedBefore = reports.sales().orderCount();

        UUID rejectedKey = key();
        CheckoutRequest reject = request(PaymentStatus.REJECTED, List.of());
        assertThat(orders.checkout(owner, rejectedKey, reject).order()).isNull();
        assertThat(orders.checkout(owner, rejectedKey, reject).paymentStatus()).isEqualTo(PaymentStatus.REJECTED);
        assertThat(payments(rejectedKey)).isEqualTo(1);
        assertThat(reports.sales().orderCount()).isEqualTo(approvedBefore);
        assertThat(orders.history(owner.userId())).isEmpty();
        assertThat(stock(productId)).isEqualTo(2);
        assertThat(carts.get(owner.userId()).count()).isEqualTo(1);

        UUID approvedKey = key();
        CheckoutRequest approve = request(PaymentStatus.APPROVED, null);
        CheckoutResult approved = orders.checkout(owner, approvedKey, approve);
        CheckoutResult replay = orders.checkout(owner, approvedKey, approve);
        assertThat(replay.order().id()).isEqualTo(approved.order().id());
        assertThat(replay.receiptToken()).isNull();
        assertThat(carts.get(owner.userId()).count()).isZero();
        assertThat(stock(productId)).isEqualTo(1);
        assertThat(orders.history(owner.userId())).hasSize(1);
        assertThat(orders.find(approved.order().id(), owner, null).id()).isEqualTo(approved.order().id());
        assertThatThrownBy(() -> orders.find(approved.order().id(), other, null))
                .isInstanceOfSatisfying(ApiException.class, error -> assertThat(error.status()).isEqualTo(HttpStatus.NOT_FOUND));
        assertThatThrownBy(() -> orders.checkout(owner, approvedKey, reject))
                .isInstanceOfSatisfying(ApiException.class, error -> assertThat(error.status()).isEqualTo(HttpStatus.CONFLICT));
    }

    @Test
    void concurrentCheckoutCannotSellBeyondInventory() throws Exception {
        long productId = product(1);
        AuthPrincipal first = customer();
        AuthPrincipal second = customer();
        carts.add(first.userId(), new LineRequest(productId, 1));
        carts.add(second.userId(), new LineRequest(productId, 1));
        CheckoutRequest request = request(PaymentStatus.APPROVED, null);
        UUID firstKey = key();
        UUID secondKey = key();
        var results = runTogether(() -> checkoutStatus(first, firstKey, request),
                () -> checkoutStatus(second, secondKey, request));

        assertThat(results).containsExactlyInAnyOrder(HttpStatus.CREATED, HttpStatus.CONFLICT);
        assertThat(stock(productId)).isZero();
        assertThat(payments(firstKey) + payments(secondKey)).isEqualTo(1);
    }

    @Test
    void simultaneousRetriesReturnSameReceiptAndChargeOnce() throws Exception {
        long productId = product(2);
        UUID key = key();
        CheckoutRequest request = request(PaymentStatus.APPROVED, List.of(new LineRequest(productId, 1)));
        var results = runTogether(() -> orders.checkout(null, key, request), () -> orders.checkout(null, key, request));

        assertThat(results.getFirst().order().id()).isEqualTo(results.getLast().order().id());
        assertThat(results.getFirst().receiptToken()).isEqualTo(results.getLast().receiptToken());
        assertThat(stock(productId)).isEqualTo(1);
        assertThat(payments(key)).isEqualTo(1);
    }

    @Test
    void checkoutRejectsOutOfBoundsQuantityBeforePersistingAnything() throws Exception {
        long productId = product(50);
        UUID key = key();
        String invalid = json.writeValueAsString(
                request(PaymentStatus.APPROVED, List.of(new LineRequest(productId, 21))));
        mvc.perform(post("/api/orders").header("Idempotency-Key", key.toString())
                        .contentType(MediaType.APPLICATION_JSON).content(invalid))
                .andExpect(status().isBadRequest());
        assertThat(stock(productId)).isEqualTo(50);
        assertThat(payments(key)).isZero();
    }

    private HttpStatus checkoutStatus(AuthPrincipal principal, UUID key, CheckoutRequest request) {
        try {
            orders.checkout(principal, key, request);
            return HttpStatus.CREATED;
        } catch (ApiException error) {
            return error.status();
        }
    }

    private static <T> List<T> runTogether(Supplier<T> left, Supplier<T> right) throws Exception {
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> waitAndRun(ready, start, left));
            var second = executor.submit(() -> waitAndRun(ready, start, right));
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            return List.of(first.get(15, TimeUnit.SECONDS), second.get(15, TimeUnit.SECONDS));
        }
    }

    private static <T> T waitAndRun(CountDownLatch ready, CountDownLatch start, Supplier<T> action) throws Exception {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("Los compradores no se sincronizaron.");
        return action.get();
    }

    private static CheckoutRequest request(PaymentStatus status, List<LineRequest> lines) {
        return new CheckoutRequest("Cliente de prueba", "comprador@example.com", "+56912345678",
                DeliveryMethod.PICKUP, null, null, null, status, lines);
    }

    private UUID key() {
        UUID key = UUID.randomUUID();
        keys.add(key);
        return key;
    }

    private long product(int stock) {
        UUID suffix = UUID.randomUUID();
        long category = jdbc.queryForObject("INSERT INTO categories(name, slug) VALUES (?, ?) RETURNING id",
                Long.class, "Categoría de prueba " + suffix, "commerce-category-" + suffix);
        categoryIds.add(category);
        long product = jdbc.queryForObject("""
                INSERT INTO products(category_id,name,slug,description,price,discount,stock,image_url)
                VALUES (?, 'Producto de prueba', ?, 'Producto para pruebas de checkout.', 10000, 10, ?,
                        'assets/img/sopranos-hoodie-real.png') RETURNING id
                """, Long.class, category, "commerce-product-" + suffix, stock);
        productIds.add(product);
        return product;
    }

    private AuthPrincipal customer() {
        long user = jdbc.queryForObject("""
                INSERT INTO users(name,email,password_hash,role_id)
                SELECT 'Cliente de prueba', ?, 'placeholder-test-only', id FROM roles WHERE name = 'CUSTOMER'
                RETURNING id
                """, Long.class, "commerce-" + UUID.randomUUID() + "@example.com");
        userIds.add(user);
        return new AuthPrincipal(user, "CUSTOMER", UUID.randomUUID());
    }

    private int stock(long productId) {
        return jdbc.queryForObject("SELECT stock FROM products WHERE id = ?", Integer.class, productId);
    }

    private int payments(UUID key) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM payments WHERE idempotency_key = ?", Integer.class, key);
    }
}
