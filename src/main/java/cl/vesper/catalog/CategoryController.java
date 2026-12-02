package cl.vesper.catalog;

import java.net.URI;
import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/categories")
@Tag(name = "Categorías", description = "Categorías públicas y mantenimiento por administradores.")
public class CategoryController {
    private final CatalogService catalog;

    CategoryController(CatalogService catalog) {
        this.catalog = catalog;
    }

    @GetMapping
    @Operation(summary = "Consultar categorías activas")
    @ApiResponse(responseCode = "200", description = "Categorías activas")
    public List<CategoryView> list() {
        return catalog.categories();
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consultar una categoría")
    @ApiResponse(responseCode = "200", description = "Detalle de la categoría")
    @ApiResponse(responseCode = "404", description = "Categoría inexistente o inactiva")
    public CategoryView get(@PathVariable long id) {
        return catalog.category(id);
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Crear una categoría", description = "Requiere rol ADMIN.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponse(responseCode = "201", description = "Categoría creada")
    @ApiResponse(responseCode = "400", description = "Datos de categoría inválidos")
    @ApiResponse(responseCode = "401", description = "Autenticación requerida")
    @ApiResponse(responseCode = "403", description = "Rol insuficiente")
    @ApiResponse(responseCode = "409", description = "Nombre de categoría duplicado")
    public ResponseEntity<CategoryView> create(@Valid @RequestBody CategoryRequest request) {
        CategoryView category = catalog.createCategory(request);
        return ResponseEntity.created(URI.create("/api/categories/" + category.id())).body(category);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Actualizar una categoría", description = "Requiere rol ADMIN.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponse(responseCode = "200", description = "Categoría actualizada")
    @ApiResponse(responseCode = "400", description = "Datos de categoría inválidos")
    @ApiResponse(responseCode = "401", description = "Autenticación requerida")
    @ApiResponse(responseCode = "403", description = "Rol insuficiente")
    @ApiResponse(responseCode = "404", description = "Categoría inexistente o inactiva")
    @ApiResponse(responseCode = "409", description = "Nombre de categoría duplicado")
    public CategoryView update(@PathVariable long id, @Valid @RequestBody CategoryRequest request) {
        return catalog.updateCategory(id, request);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Retirar una categoría", description = "Requiere rol ADMIN.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponse(responseCode = "204", description = "Categoría retirada")
    @ApiResponse(responseCode = "401", description = "Autenticación requerida")
    @ApiResponse(responseCode = "403", description = "Rol insuficiente")
    @ApiResponse(responseCode = "404", description = "Categoría inexistente o inactiva")
    @ApiResponse(responseCode = "409", description = "La categoría contiene productos activos")
    public ResponseEntity<Void> delete(@PathVariable long id) {
        catalog.deleteCategory(id);
        return ResponseEntity.noContent().build();
    }
}
