package cl.vesper.catalog;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import cl.vesper.exception.ApiException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
class CatalogService {
    private final ProductRepository products;
    private final CategoryRepository categories;

    CatalogService(ProductRepository products, CategoryRepository categories) {
        this.products = products;
        this.categories = categories;
    }

    List<ProductView> products(String query, Long categoryId, String category,
                               Boolean available, Boolean offers) {
        return products.findPublicProducts(searchTerm(query), categoryId == null ? 0 : categoryId,
                        searchTerm(category), available == null, Boolean.TRUE.equals(available),
                        offers == null, Boolean.TRUE.equals(offers))
                .stream()
                .map(ProductView::from)
                .toList();
    }

    ProductView product(long id) {
        return products.findPublicById(id)
                .map(ProductView::from)
                .orElseThrow(() -> ApiException.notFound("Producto no encontrado."));
    }

    @Transactional
    ProductView createProduct(ProductRequest request) {
        Category category = activeCategoryForUpdate(request.categoryId());
        Product product = products.save(new Product(request, category, slug(request.name())));
        return ProductView.from(product);
    }

    @Transactional
    ProductView updateProduct(long id, ProductRequest request) {
        Product product = activeProductForUpdate(id);
        Category category = activeCategoryForUpdate(request.categoryId());
        product.update(request, category);
        return ProductView.from(product);
    }

    @Transactional
    void deleteProduct(long id) {
        activeProductForUpdate(id).deactivate();
    }

    List<CategoryView> categories() {
        return categories.findByActiveTrueOrderByIdAsc().stream().map(CategoryView::from).toList();
    }

    CategoryView category(long id) {
        return categories.findByIdAndActiveTrue(id)
                .map(CategoryView::from)
                .orElseThrow(() -> ApiException.notFound("Categoría no encontrada."));
    }

    @Transactional
    CategoryView createCategory(CategoryRequest request) {
        if (categories.existsByActiveTrueAndNameIgnoreCase(request.name())) {
            throw ApiException.conflict("Ya existe una categoría con ese nombre.");
        }
        Category category = categories.save(new Category(request, slug(request.name())));
        return CategoryView.from(category);
    }

    @Transactional
    CategoryView updateCategory(long id, CategoryRequest request) {
        Category category = activeCategoryForUpdate(id);
        if (categories.existsByActiveTrueAndNameIgnoreCaseAndIdNot(request.name(), id)) {
            throw ApiException.conflict("Ya existe una categoría con ese nombre.");
        }
        category.update(request);
        return CategoryView.from(category);
    }

    @Transactional
    void deleteCategory(long id) {
        Category category = activeCategoryForUpdate(id);
        if (products.existsByCategoryIdAndActiveTrue(id)) {
            throw ApiException.conflict("No puedes eliminar una categoría que tiene productos activos.");
        }
        category.deactivate();
    }

    private Product activeProductForUpdate(long id) {
        return products.findAllByIdForUpdate(List.of(id)).stream()
                .filter(Product::isActive)
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("Producto no encontrado."));
    }

    private Category activeCategoryForUpdate(long id) {
        return categories.findActiveForUpdate(id)
                .orElseThrow(() -> ApiException.notFound("Categoría no encontrada."));
    }

    private static String searchTerm(String input) {
        return input == null ? "" : input.strip().toLowerCase(Locale.ROOT);
    }

    private static String slug(String name) {
        String base = Normalizer.normalize(name, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-|-$", "");
        return (base.isEmpty() ? "item" : base) + "-" + UUID.randomUUID();
    }
}
