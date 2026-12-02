package cl.vesper.commerce;

import cl.vesper.catalog.Product;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Entity
@Table(name = "carts")
public class Cart {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @OneToMany(mappedBy = "cart", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<CartItem> items = new ArrayList<>();

    protected Cart() {}

    List<CartItem> getItems() {
        return items;
    }

    Optional<CartItem> findItem(long productId) {
        return items.stream().filter(item -> item.getProductId() == productId).findFirst();
    }

    void add(Product product, int quantity) {
        items.add(new CartItem(this, product, quantity));
        touch();
    }

    void change(CartItem item, int quantity) {
        item.setQuantity(quantity);
        touch();
    }

    void remove(long productId) {
        if (items.removeIf(item -> item.getProductId() == productId)) touch();
    }

    void removeInactive() {
        if (items.removeIf(item -> !item.getProduct().isActive())) touch();
    }

    void clear() {
        if (!items.isEmpty()) {
            items.clear();
            touch();
        }
    }

    private void touch() {
        updatedAt = Instant.now();
    }
}
