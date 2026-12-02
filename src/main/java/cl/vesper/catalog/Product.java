package cl.vesper.catalog;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;

import cl.vesper.exception.ApiException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "products")
public class Product {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private Category category;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(nullable = false, length = 160)
    private String slug;

    @Column(nullable = false, length = 1000)
    private String description;

    @Column(nullable = false, precision = 8, scale = 0)
    private BigDecimal price;

    @Column(nullable = false)
    private int discount;

    @Column(nullable = false)
    private int stock;

    @Column(nullable = false, length = 1000)
    private String imageUrl;

    @Column(nullable = false)
    private boolean active;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    protected Product() {
    }

    Product(ProductRequest request, Category category, String slug) {
        this.slug = slug;
        this.active = true;
        this.createdAt = Instant.now();
        update(request, category);
    }

    void update(ProductRequest request, Category nextCategory) {
        category = nextCategory;
        name = request.name();
        description = request.description();
        price = request.price();
        discount = request.discount();
        stock = request.stock();
        imageUrl = request.imageUrl();
        updatedAt = Instant.now();
    }

    void deactivate() {
        active = false;
        updatedAt = Instant.now();
    }

    public void decreaseStock(int quantity) {
        if (quantity < 1) {
            throw ApiException.badRequest("La cantidad debe ser positiva.");
        }
        if (!active || quantity > stock) {
            throw ApiException.conflict("Stock insuficiente para " + name + ".");
        }
        stock -= quantity;
        updatedAt = Instant.now();
    }

    public BigDecimal effectivePrice() {
        return price.multiply(BigDecimal.valueOf(100 - discount, 2))
                .setScale(0, RoundingMode.HALF_UP).max(BigDecimal.ONE);
    }

    public Long getId() {
        return id;
    }

    public Category getCategory() {
        return category;
    }

    public String getName() {
        return name;
    }

    public String getSlug() {
        return slug;
    }

    public String getDescription() {
        return description;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public int getDiscount() {
        return discount;
    }

    public int getStock() {
        return stock;
    }

    public String getImageUrl() {
        return imageUrl;
    }

    public boolean isActive() {
        return active;
    }
}
