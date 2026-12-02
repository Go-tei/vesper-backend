package cl.vesper.catalog;

import java.net.URI;
import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/products")
@Tag(name = "Productos", description = "Catálogo público y mantenimiento por administradores.")
public class ProductController {
    private final CatalogService catalog;

    ProductController(CatalogService catalog) {
        this.catalog = catalog;
    }

    @GetMapping
    @Operation(summary = "Consultar productos", description = "Lista productos activos por identificador ascendente.")
    @ApiResponse(responseCode = "200", description = "Catálogo filtrado")
    @ApiResponse(responseCode = "400", description = "Filtro inválido")
    public List<ProductView> list(
            @Parameter(description = "Texto en el nombre o la descripción", example = "noir")
            @RequestParam(required = false) @Size(max = 120) String q,
            @Parameter(description = "Identificador de la categoría", example = "1")
            @RequestParam(required = false) @Positive Long categoryId,
            @Parameter(description = "Nombre o slug de la categoría", example = "poleron")
            @RequestParam(required = false) @Size(max = 100) String category,
            @Parameter(description = "Con true busca con stock, con false busca agotados.")
            @RequestParam(required = false) Boolean available,
            @Parameter(description = "Con true busca con descuento, con false busca a precio normal.")
            @RequestParam(required = false) Boolean offers
    ) {
        return catalog.products(q, categoryId, category, available, offers);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consultar el detalle de un producto activo")
    @ApiResponse(responseCode = "200", description = "Detalle del producto")
    @ApiResponse(responseCode = "404", description = "Producto inexistente o inactivo")
    public ProductView get(@PathVariable long id) {
        return catalog.product(id);
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Crear un producto", description = "Requiere rol ADMIN.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponse(responseCode = "201", description = "Producto creado")
    @ApiResponse(responseCode = "400", description = "Datos de producto inválidos")
    @ApiResponse(responseCode = "401", description = "Autenticación requerida")
    @ApiResponse(responseCode = "403", description = "Rol insuficiente")
    @ApiResponse(responseCode = "404", description = "Categoría inexistente o inactiva")
    public ResponseEntity<ProductView> create(@Valid @RequestBody ProductRequest request) {
        ProductView product = catalog.createProduct(request);
        return ResponseEntity.created(URI.create("/api/products/" + product.id())).body(product);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Actualizar un producto", description = "Requiere rol ADMIN.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponse(responseCode = "200", description = "Producto actualizado")
    @ApiResponse(responseCode = "400", description = "Datos de producto inválidos")
    @ApiResponse(responseCode = "401", description = "Autenticación requerida")
    @ApiResponse(responseCode = "403", description = "Rol insuficiente")
    @ApiResponse(responseCode = "404", description = "Producto o categoría inexistente o inactiva")
    public ProductView update(@PathVariable long id, @Valid @RequestBody ProductRequest request) {
        return catalog.updateProduct(id, request);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Retirar un producto", description = "Requiere rol ADMIN. Conserva el historial de ventas.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponse(responseCode = "204", description = "Producto retirado")
    @ApiResponse(responseCode = "401", description = "Autenticación requerida")
    @ApiResponse(responseCode = "403", description = "Rol insuficiente")
    @ApiResponse(responseCode = "404", description = "Producto inexistente o inactivo")
    public ResponseEntity<Void> delete(@PathVariable long id) {
        catalog.deleteProduct(id);
        return ResponseEntity.noContent().build();
    }
}
