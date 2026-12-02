package cl.vesper.catalog;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record ProductRequest(
        @Schema(example = "1")
        @NotNull(message = "Selecciona una categoría.")
        @Positive(message = "Selecciona una categoría válida.")
        Long categoryId,

        @Schema(example = "Polera Neo Noir")
        @NotBlank(message = "Ingresa el nombre del producto.")
        @Size(min = 3, max = 120, message = "El nombre debe tener entre 3 y 120 caracteres.")
        String name,

        @Schema(example = "Polera gráfica de la colección urbana.")
        @NotBlank(message = "Ingresa la descripción del producto.")
        @Size(min = 10, max = 1000, message = "La descripción debe tener entre 10 y 1000 caracteres.")
        String description,

        @Schema(example = "25990")
        @NotNull(message = "Ingresa el precio en pesos chilenos.")
        @Digits(integer = 8, fraction = 0, message = "El precio debe ser un entero en pesos chilenos.")
        @DecimalMin(value = "1", message = "El precio mínimo es $1.")
        @DecimalMax(value = "10000000", message = "El precio máximo es $10.000.000.")
        BigDecimal price,

        @Schema(example = "15")
        @NotNull(message = "Ingresa el descuento. Usa 0 si no hay oferta.")
        @Min(value = 0, message = "El descuento no puede ser menor que 0%.")
        @Max(value = 90, message = "El descuento máximo es 90%.")
        Integer discount,

        @Schema(example = "12")
        @NotNull(message = "Ingresa el stock disponible.")
        @Min(value = 0, message = "El stock no puede ser negativo.")
        @Max(value = 100000, message = "El stock máximo es 100.000 unidades.")
        Integer stock,

        @Schema(example = "assets/img/psycho-tee-real.png")
        @NotBlank(message = "Ingresa la ruta o URL de la imagen.")
        @Size(max = 1000, message = "La URL admite hasta 1000 caracteres.")
        @Pattern(regexp = "^(?:assets/img/[A-Za-z0-9_][A-Za-z0-9_.-]*|https://[^\\s]+)$",
                message = "Usa una imagen de assets/img/ o una dirección HTTPS válida.")
        String imageUrl
) {
    public ProductRequest {
        name = name == null ? null : name.strip();
        description = description == null ? null : description.strip();
        imageUrl = imageUrl == null ? null : imageUrl.strip();
    }
}
