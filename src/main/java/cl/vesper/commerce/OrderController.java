package cl.vesper.commerce;

import cl.vesper.commerce.CommerceModels.CheckoutRequest;
import cl.vesper.commerce.CommerceModels.CheckoutResult;
import cl.vesper.commerce.CommerceModels.OrderView;
import cl.vesper.commerce.CommerceModels.PaymentStatus;
import cl.vesper.commerce.CommerceModels.StatusRequest;
import cl.vesper.security.AuthPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Pedidos")
public class OrderController {
    private static final String RECEIPT_COOKIE = "vesper_receipt";

    private final OrderService orders;
    private final boolean secureCookies;

    public OrderController(OrderService orders, @Value("${app.cookie.secure:false}") boolean secureCookies) {
        this.orders = orders;
        this.secureCookies = secureCookies;
    }

    @PostMapping("/api/orders")
    @Operation(summary = "Confirma una compra con pago académico",
            description = "Acepta Bearer JWT para usar el carrito de la cuenta. Un visitante envía sus líneas. "
                    + "El servidor determina precios, disponibilidad y costo de entrega.",
            responses = {
                @ApiResponse(responseCode = "201", description = "Aprobación con pedido y comprobante", useReturnTypeSchema = true),
                @ApiResponse(responseCode = "200", description = "Rechazo simulado sin pedido", useReturnTypeSchema = true),
                @ApiResponse(responseCode = "400", description = "Datos incompletos o inválidos"),
                @ApiResponse(responseCode = "409", description = "Inventario insuficiente o clave ya utilizada para otros datos")
            })
    ResponseEntity<CheckoutResult> checkout(@Parameter(hidden = true) @AuthenticationPrincipal AuthPrincipal principal,
            @Parameter(description = "UUID aleatorio v4. Reutilizar al reintentar la misma solicitud.")
            @RequestHeader("Idempotency-Key") UUID idempotencyKey, @Valid @RequestBody CheckoutRequest request) {
        CheckoutResult result = orders.checkout(principal, idempotencyKey, request);
        if (result.paymentStatus() == PaymentStatus.REJECTED) {
            return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(result);
        }
        String receiptPath = "/api/orders/" + result.order().id();
        var response = ResponseEntity.created(URI.create(receiptPath)).cacheControl(CacheControl.noStore());
        if (result.receiptToken() != null) {
            ResponseCookie receipt = ResponseCookie.from(RECEIPT_COOKIE, result.receiptToken())
                    .httpOnly(true).secure(secureCookies).sameSite("Lax")
                    .path(receiptPath).maxAge(Duration.ofDays(1)).build();
            response.header(HttpHeaders.SET_COOKIE, receipt.toString());
        }
        return response.body(result);
    }

    @GetMapping("/api/orders/me")
    @Operation(summary = "Lista las compras propias", security = @SecurityRequirement(name = "bearerAuth"))
    List<OrderView> history(@Parameter(hidden = true) @AuthenticationPrincipal AuthPrincipal principal) {
        return orders.history(principal.userId());
    }

    @GetMapping("/api/orders/{id}")
    @Operation(summary = "Consulta un comprobante académico",
            description = "Acceso para el propietario o un administrador con Bearer JWT, "
                    + "o con la cookie HttpOnly o el encabezado del comprobante visitante.",
            responses = {
                @ApiResponse(responseCode = "200", description = "Comprobante", useReturnTypeSchema = true),
                @ApiResponse(responseCode = "404", description = "Pedido inexistente o acceso no autorizado")
            })
    ResponseEntity<OrderView> get(@PathVariable UUID id,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthPrincipal principal,
            @RequestHeader(name = "X-Receipt-Token", required = false) String receiptToken,
            @Parameter(hidden = true) @CookieValue(name = RECEIPT_COOKIE, required = false) String receiptCookie) {
        String capability = receiptToken == null ? receiptCookie : receiptToken;
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(orders.find(id, principal, capability));
    }

    @GetMapping("/api/admin/orders")
    @Operation(summary = "Lista los pedidos aprobados para el rol ADMIN",
            security = @SecurityRequirement(name = "bearerAuth"))
    List<OrderView> list() {
        return orders.list();
    }

    @PatchMapping("/api/admin/orders/{id}/status")
    @Operation(summary = "Actualiza el estado de entrega con rol ADMIN",
            security = @SecurityRequirement(name = "bearerAuth"),
            description = "CONFIRMED → PROCESSING → READY (retiro) o SHIPPED (despacho) → DELIVERED.",
            responses = {
                @ApiResponse(responseCode = "200", description = "Pedido actualizado", useReturnTypeSchema = true),
                @ApiResponse(responseCode = "403", description = "Rol insuficiente"),
                @ApiResponse(responseCode = "404", description = "Pedido no encontrado"),
                @ApiResponse(responseCode = "409", description = "Transición no permitida")
            })
    OrderView changeStatus(@PathVariable UUID id, @Valid @RequestBody StatusRequest request) {
        return orders.changeStatus(id, request.status());
    }
}
