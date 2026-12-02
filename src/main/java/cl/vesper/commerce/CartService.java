package cl.vesper.commerce;

import static cl.vesper.commerce.CommerceModels.MAX_QUANTITY;

import cl.vesper.catalog.Product;
import cl.vesper.catalog.ProductRepository;
import cl.vesper.commerce.CommerceModels.CartLine;
import cl.vesper.commerce.CommerceModels.CartView;
import cl.vesper.commerce.CommerceModels.LineRequest;
import cl.vesper.exception.ApiException;
import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CartService {
    private final CartRepository carts;
    private final ProductRepository products;

    public CartService(CartRepository carts, ProductRepository products) {
        this.carts = carts;
        this.products = products;
    }

    @Transactional
    public CartView get(long userId) {
        return carts.findByUserIdForUpdate(userId)
                .map(this::pruneAndView)
                .orElseGet(CartService::empty);
    }

    @Transactional
    public CartView add(long userId, LineRequest request) {
        Cart cart = lock(userId);
        cart.removeInactive();
        Product product = activeProduct(request.productId());
        CartItem existing = cart.findItem(request.productId()).orElse(null);
        int quantity = request.quantity() + (existing == null ? 0 : existing.getQuantity());
        checkStock(product, quantity);
        if (existing == null) {
            cart.add(product, quantity);
        } else {
            cart.change(existing, quantity);
        }
        return view(cart);
    }

    @Transactional
    public CartView replace(long userId, long productId, int quantity) {
        Cart cart = lock(userId);
        cart.removeInactive();
        CartItem item = cart.findItem(productId)
                .orElseThrow(() -> ApiException.notFound("Producto no encontrado en el carrito."));
        checkStock(item.getProduct(), quantity);
        cart.change(item, quantity);
        return view(cart);
    }

    @Transactional
    public CartView merge(long userId, List<LineRequest> items) {
        Cart cart = lock(userId);
        cart.removeInactive();
        var seen = new HashSet<Long>();
        for (LineRequest line : items) {
            if (!seen.add(line.productId())) {
                throw ApiException.badRequest("El carrito incluye productos duplicados.");
            }
            Product product = activeProduct(line.productId());
            CartItem existing = cart.findItem(line.productId()).orElse(null);
            int quantity = existing == null ? line.quantity() : Math.max(existing.getQuantity(), line.quantity());
            checkStock(product, quantity);
            if (existing == null) {
                cart.add(product, quantity);
            } else if (quantity != existing.getQuantity()) {
                cart.change(existing, quantity);
            }
        }
        return view(cart);
    }

    @Transactional
    public CartView remove(long userId, long productId) {
        return carts.findByUserIdForUpdate(userId).map(cart -> {
            cart.remove(productId);
            return pruneAndView(cart);
        }).orElseGet(CartService::empty);
    }

    @Transactional
    public CartView clear(long userId) {
        carts.findByUserIdForUpdate(userId).ifPresent(Cart::clear);
        return empty();
    }

    Cart lock(long userId) {
        carts.insertIfMissing(userId);
        return carts.findByUserIdForUpdate(userId).orElseThrow();
    }

    static void checkStock(Product product, int quantity) {
        if (quantity < 1 || quantity > MAX_QUANTITY) {
            throw ApiException.badRequest("Ingresa entre 1 y 20 unidades por producto.");
        }
        if (!product.isActive() || quantity > product.getStock()) {
            throw ApiException.conflict("Stock insuficiente para " + product.getName() + ".");
        }
    }

    private Product activeProduct(long productId) {
        return products.findById(productId).filter(Product::isActive)
                .orElseThrow(() -> ApiException.notFound("Producto no disponible."));
    }

    private CartView pruneAndView(Cart cart) {
        cart.removeInactive();
        return view(cart);
    }

    private static CartView view(Cart cart) {
        List<CartLine> items = cart.getItems().stream().map(item -> {
            Product product = item.getProduct();
            int quantity = item.getQuantity();
            BigDecimal unitPrice = product.effectivePrice();
            return new CartLine(product.getId(), quantity, unitPrice,
                    unitPrice.multiply(BigDecimal.valueOf(quantity)), quantity <= product.getStock());
        }).toList();
        BigDecimal subtotal = items.stream().map(CartLine::subtotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        int count = items.stream().mapToInt(CartLine::quantity).sum();
        return new CartView(items, subtotal, count);
    }

    private static CartView empty() {
        return new CartView(List.of(), BigDecimal.ZERO, 0);
    }
}
