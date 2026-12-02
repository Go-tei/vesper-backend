package cl.vesper.auth;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

public final class AuthDtos {
    private AuthDtos() {
    }

    public record RegisterRequest(
            @NotBlank @Size(max = 120) @Schema(example = "Nombre Ejemplo") String name,
            @NotBlank @Email @Size(max = 254) @Schema(example = "cliente@example.com") String email,
            @NotBlank @Size(min = 8, max = 72) @Schema(accessMode = Schema.AccessMode.WRITE_ONLY) String password) {
    }

    public record LoginRequest(
            @NotBlank @Email @Size(max = 254) @Schema(example = "cliente@example.com") String email,
            @NotBlank @Size(max = 72) @Schema(accessMode = Schema.AccessMode.WRITE_ONLY) String password) {
    }

    public record AddressInput(
            @NotBlank @Size(max = 180) @Schema(example = "Av. Ejemplo 123") String street,
            @Size(max = 20) String number,
            @Size(max = 30) String apartment,
            @NotBlank @Size(max = 100) @Schema(example = "Santiago") String commune,
            @NotBlank @Size(max = 100) @Schema(example = "Metropolitana") String region,
            @Size(max = 20) String postalCode) {
    }

    public record AddressView(long id, String street, String number, String apartment, String commune,
                              String region, String postalCode) {
    }

    public record ProfileRequest(
            @NotBlank @Size(max = 120) String name,
            @NotBlank @Email @Size(max = 254) String email,
            @Size(max = 30) String phone,
            @Size(max = 72) @Schema(accessMode = Schema.AccessMode.WRITE_ONLY) String password,
            @Size(max = 72) @Schema(accessMode = Schema.AccessMode.WRITE_ONLY) String currentPassword,
            @Valid AddressInput address) {
    }

    public record AdminUserRequest(
            @NotBlank @Size(max = 120) String name,
            @NotBlank @Email @Size(max = 254) String email,
            @Size(max = 72) @Schema(accessMode = Schema.AccessMode.WRITE_ONLY) String password,
            @Size(max = 30) String phone,
            @NotNull RoleName role,
            @NotNull Boolean active,
            @Valid AddressInput address) {
    }

    public record UserView(long id, String name, String email, RoleName role, String phone, boolean active,
                           AddressView address) {
    }

    public record SessionResponse(String accessToken, UserView user) {
    }
}
