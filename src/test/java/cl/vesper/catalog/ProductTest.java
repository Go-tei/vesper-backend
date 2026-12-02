package cl.vesper.catalog;

import java.math.BigDecimal;

import cl.vesper.exception.ApiException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProductTest {
    @Test
    void roundsDiscountedPricesHalfUpAndKeepsPositiveClp() {
        assertThat(product("3", 50, 4).effectivePrice()).isEqualByComparingTo("2");
        assertThat(product("1", 90, 4).effectivePrice()).isEqualByComparingTo("1");
        assertThat(product("26990", 20, 4).effectivePrice()).isEqualByComparingTo("21592");
    }

    @Test
    void decreasesStockOnlyForValidQuantitiesOnActiveProducts() {
        Product product = product("16990", 0, 5);

        assertThatThrownBy(() -> product.decreaseStock(0))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("cantidad");
        assertThatThrownBy(() -> product.decreaseStock(6))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("Stock insuficiente");

        product.decreaseStock(3);
        assertThat(product.getStock()).isEqualTo(2);

        product.deactivate();
        assertThatThrownBy(() -> product.decreaseStock(1))
                .isInstanceOf(ApiException.class);
        assertThat(product.getStock()).isEqualTo(2);
    }

    private Product product(String price, int discount, int stock) {
        Category category = new Category(new CategoryRequest("Polera", ""), "polera");
        ProductRequest request = new ProductRequest(1L, "Polera Noir", "Polera gráfica de colección.",
                new BigDecimal(price), discount, stock, "assets/img/psycho-tee-real.png");
        return new Product(request, category, "polera-noir");
    }
}
