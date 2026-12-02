package cl.vesper.catalog;

public record CategoryView(Long id, String name, String slug, String description, boolean active) {
    static CategoryView from(Category category) {
        return new CategoryView(category.getId(), category.getName(), category.getSlug(),
                category.getDescription(), category.isActive());
    }
}
