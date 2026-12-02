package cl.vesper.catalog;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CategoryRequest(
        @Schema(example = "Polera")
        @NotBlank(message = "Ingresa el nombre de la categoría.")
        @Size(min = 3, max = 60, message = "El nombre debe tener entre 3 y 60 caracteres.")
        String name,

        @Schema(example = "Poleras de la colección VESPER.")
        @Size(max = 500, message = "La descripción admite hasta 500 caracteres.")
        String description
) {
    public CategoryRequest {
        name = name == null ? null : name.strip();
        description = description == null ? "" : description.strip();
    }
}
