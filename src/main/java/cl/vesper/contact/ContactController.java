package cl.vesper.contact;

import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Contacto", description = "Recepción de consultas y seguimiento administrativo.")
public class ContactController {
    private final ContactService contact;

    ContactController(ContactService contact) {
        this.contact = contact;
    }

    @PostMapping("/api/contact")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Registrar una consulta", description = "Guarda el mensaje en la bandeja de la tienda.")
    @ApiResponse(responseCode = "201", description = "Consulta recibida")
    @ApiResponse(responseCode = "400", description = "Datos de contacto inválidos")
    public ContactReceipt submit(@Valid @RequestBody ContactRequest request) {
        return contact.submit(request);
    }

    @GetMapping("/api/admin/contact")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Consultar la bandeja de contacto", description = "Requiere rol ADMIN.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponse(responseCode = "200", description = "Consultas ordenadas de la más reciente a la más antigua")
    @ApiResponse(responseCode = "401", description = "Autenticación requerida")
    @ApiResponse(responseCode = "403", description = "Rol insuficiente")
    public List<ContactView> list() {
        return contact.list();
    }

    @PatchMapping("/api/admin/contact/{id}/status")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Actualizar el estado de una consulta", description = "Requiere rol ADMIN.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponse(responseCode = "200", description = "Consulta actualizada")
    @ApiResponse(responseCode = "400", description = "Estado inválido")
    @ApiResponse(responseCode = "401", description = "Autenticación requerida")
    @ApiResponse(responseCode = "403", description = "Rol insuficiente")
    @ApiResponse(responseCode = "404", description = "Consulta inexistente")
    public ContactView update(@PathVariable long id, @Valid @RequestBody ContactStatusRequest request) {
        return contact.updateStatus(id, request.status());
    }

    public record ContactStatusRequest(
            @Schema(example = "IN_PROGRESS")
            @NotNull(message = "Selecciona un estado válido.")
            ContactStatus status
    ) {
    }
}
