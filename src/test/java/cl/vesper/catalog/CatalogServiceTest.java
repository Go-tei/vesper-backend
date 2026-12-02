package cl.vesper.catalog;

import java.util.List;

import cl.vesper.exception.ApiException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CatalogServiceTest {
    @Mock ProductRepository products;
    @Mock CategoryRepository categories;
    @InjectMocks CatalogService catalog;

    @Test
    void normalizesSearchTermsAndDistinguishesExplicitFalseFromOmittedFilters() {
        when(products.findPublicProducts("noir", 0, "polerón", false, false, true, false))
                .thenReturn(List.of());

        assertThat(catalog.products(" Noir ", null, " Polerón ", false, null)).isEmpty();

        verify(products).findPublicProducts("noir", 0, "polerón", false, false, true, false);
    }

    @Test
    void refusesDuplicateActiveCategoryNames() {
        when(categories.existsByActiveTrueAndNameIgnoreCase("Polera")).thenReturn(true);

        assertThatThrownBy(() -> catalog.createCategory(new CategoryRequest(" Polera ", "")))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("Ya existe una categoría");
    }
}
