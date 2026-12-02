package cl.vesper.catalog;

import java.math.BigDecimal;

public record ProductView(
        Long id,
        Long categoryId,
        String category,
        String name,
        String slug,
        String description,
        BigDecimal price,
        int discount,
        int stock,
        String imageUrl,
        boolean active,
        BigDecimal effectivePrice
) {
    public static ProductView from(Product product) {
        Category category = product.getCategory();
        return new ProductView(product.getId(), category.getId(), category.getName(),
                product.getName(), product.getSlug(), product.getDescription(), product.getPrice(),
                product.getDiscount(), product.getStock(), product.getImageUrl(), product.isActive(),
                product.effectivePrice());
    }
}
