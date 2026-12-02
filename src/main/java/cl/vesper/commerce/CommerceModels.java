package cl.vesper.commerce;

import cl.vesper.catalog.ProductView;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class CommerceModels {
    public static final int MAX_QUANTITY = 20;

    private CommerceModels() {}

    public enum DeliveryMethod { PICKUP, SHIPPING }
    public enum PaymentStatus { APPROVED, REJECTED }
    public enum OrderStatus { CONFIRMED, PROCESSING, READY, SHIPPED, DELIVERED }

    public record LineRequest(
            @NotNull @Positive Long productId,
            @NotNull @Min(1) @Max(MAX_QUANTITY) Integer quantity) {}

    public record QuantityRequest(@NotNull @Min(1) @Max(MAX_QUANTITY) Integer quantity) {}

    public record MergeRequest(@NotNull List<@NotNull @Valid LineRequest> items) {}

    public record CartLine(long productId, int quantity, BigDecimal unitPrice, BigDecimal subtotal,
            boolean available) {}

    public record CartView(List<CartLine> items, BigDecimal subtotal, int count) {}

    public record CheckoutRequest(
            @NotBlank @Size(min = 3, max = 100) String name,
            @NotBlank @Email @Size(max = 150) String email,
            @NotBlank @Pattern(regexp = "\\+?[0-9 ()-]{8,20}") String phone,
            @NotNull DeliveryMethod deliveryMethod,
            @Size(max = 200) String address,
            @Size(max = 200) String commune,
            @Size(max = 200) String region,
            @NotNull PaymentStatus paymentOutcome,
            @Schema(description = "Required for visitors. Authenticated checkout uses the stored cart.")
            List<@NotNull @Valid LineRequest> items) {}

    public record CustomerView(String name, String email, String phone, DeliveryMethod deliveryMethod,
            String address, String commune, String region) {}

    public record OrderLine(long productId, String productName, BigDecimal unitPrice,
            int quantity, BigDecimal subtotal) {}

    public record OrderView(UUID id, Long userId, Instant createdAt, CustomerView customer,
            List<OrderLine> items, BigDecimal subtotal, BigDecimal shippingCost, BigDecimal total,
            OrderStatus status, PaymentStatus paymentStatus) {}

    public record CheckoutResult(PaymentStatus paymentStatus, OrderView order,
            @Schema(description = "Receipt capability provided only for an approved visitor checkout")
            String receiptToken) {}

    public record StatusRequest(@NotNull OrderStatus status) {}

    public record ProductSales(long productId, String productName, long unitsSold, BigDecimal totalSales) {}

    public record SalesReport(long orderCount, BigDecimal totalSales, long unitsSold,
            List<ProductSales> topProducts) {}

    public record CategoryStock(long categoryId, String categoryName, long productCount, long unitsInStock) {}

    public record StockReport(List<ProductView> criticalProducts, List<CategoryStock> categories) {}

    public record Dashboard(long productCount, long userCount, long orderCount, BigDecimal totalSales,
            List<OrderView> recentOrders, long criticalStockCount) {}
}
