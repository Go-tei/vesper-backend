package cl.vesper.commerce;

import cl.vesper.commerce.CommerceModels.CartView;
import cl.vesper.commerce.CommerceModels.LineRequest;
import cl.vesper.commerce.CommerceModels.MergeRequest;
import cl.vesper.commerce.CommerceModels.QuantityRequest;
import cl.vesper.security.AuthPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/cart")
@Tag(name = "Carrito")
@SecurityRequirement(name = "bearerAuth")
public class CartController {
    private final CartService carts;

    public CartController(CartService carts) {
        this.carts = carts;
    }

    @GetMapping
    @Operation(summary = "Consulta el carrito de la cuenta actual")
    CartView get(@AuthenticationPrincipal AuthPrincipal principal) {
        return carts.get(principal.userId());
    }

    @PostMapping("/items")
    @Operation(summary = "Agrega unidades al carrito")
    CartView add(@AuthenticationPrincipal AuthPrincipal principal, @Valid @RequestBody LineRequest request) {
        return carts.add(principal.userId(), request);
    }

    @PutMapping("/items/{productId}")
    @Operation(summary = "Fija la cantidad de un producto del carrito")
    CartView change(@AuthenticationPrincipal AuthPrincipal principal, @Positive @PathVariable long productId,
            @Valid @RequestBody QuantityRequest request) {
        return carts.replace(principal.userId(), productId, request.quantity());
    }

    @DeleteMapping("/items/{productId}")
    @Operation(summary = "Elimina un producto del carrito")
    CartView remove(@AuthenticationPrincipal AuthPrincipal principal, @Positive @PathVariable long productId) {
        return carts.remove(principal.userId(), productId);
    }

    @DeleteMapping
    @Operation(summary = "Vacía el carrito de la cuenta actual")
    CartView clear(@AuthenticationPrincipal AuthPrincipal principal) {
        return carts.clear(principal.userId());
    }

    @PostMapping("/merge")
    @Operation(summary = "Integra un carrito visitante",
            description = "Si el mismo producto está en ambos carritos, conserva la mayor cantidad. "
                    + "Repetir la integración con las mismas líneas no las duplica.")
    CartView merge(@AuthenticationPrincipal AuthPrincipal principal, @Valid @RequestBody MergeRequest request) {
        return carts.merge(principal.userId(), request.items());
    }
}
