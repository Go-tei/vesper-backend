package cl.vesper.contact;

import java.util.Locale;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ContactRequest(
        @Schema(example = "Camila Soto")
        @NotBlank(message = "Ingresa tu nombre.")
        @Size(min = 3, max = 100, message = "El nombre debe tener entre 3 y 100 caracteres.")
        String name,

        @Schema(example = "camila@example.com")
        @NotBlank(message = "Ingresa tu correo electrónico.")
        @Email(message = "Ingresa un correo electrónico válido.")
        @Pattern(regexp = "^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$",
                message = "Incluye el dominio completo, por ejemplo nombre@example.com.")
        @Size(max = 254, message = "El correo admite hasta 254 caracteres.")
        String email,

        @Schema(example = "Tallas y stock")
        @NotBlank(message = "Selecciona un motivo.")
        @Size(max = 100, message = "El motivo admite hasta 100 caracteres.")
        String subject,

        @Schema(example = "¿Cuándo volverá a estar disponible la polera?")
        @NotBlank(message = "Escribe tu consulta.")
        @Size(min = 10, max = 2000, message = "El mensaje debe tener entre 10 y 2000 caracteres.")
        String message
) {
    public ContactRequest {
        name = name == null ? null : name.strip();
        email = email == null ? null : email.strip().toLowerCase(Locale.ROOT);
        subject = subject == null ? null : subject.strip();
        message = message == null ? null : message.strip();
    }
}
