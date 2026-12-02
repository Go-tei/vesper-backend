package cl.vesper.auth;

import cl.vesper.auth.AuthDtos.AdminUserRequest;
import cl.vesper.auth.AuthDtos.ProfileRequest;
import cl.vesper.auth.AuthDtos.UserView;
import cl.vesper.security.AuthPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/users")
@SecurityRequirement(name = "bearerAuth")
public class UserController {
    private final UserService users;

    public UserController(UserService users) {
        this.users = users;
    }

    @GetMapping("/me")
    @Operation(summary = "Consulta tu propio perfil")
    public UserView ownProfile(@Parameter(hidden = true) @AuthenticationPrincipal AuthPrincipal principal) {
        return users.find(principal.userId());
    }

    @PutMapping("/me")
    @Operation(summary = "Actualiza tus datos de perfil y dirección")
    public UserView ownUpdate(@Parameter(hidden = true) @AuthenticationPrincipal AuthPrincipal principal,
                              @Valid @RequestBody ProfileRequest request) {
        return users.updateProfile(principal, request);
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Lista las cuentas", description = "Rol ADMIN.")
    public List<UserView> list() {
        return users.list();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Consulta una cuenta por ID", description = "Rol ADMIN.")
    public UserView get(@PathVariable long id) {
        return users.find(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Crea una cuenta con el rol autorizado", description = "Rol ADMIN.")
    public UserView create(@Parameter(hidden = true) @AuthenticationPrincipal AuthPrincipal principal,
                           @Valid @RequestBody AdminUserRequest request) {
        return users.createAdministered(principal.userId(), request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Actualiza una cuenta y su estado", description = "Rol ADMIN.")
    public UserView update(@Parameter(hidden = true) @AuthenticationPrincipal AuthPrincipal principal,
                           @PathVariable long id, @Valid @RequestBody AdminUserRequest request) {
        return users.updateAdministered(principal.userId(), id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Desactiva una cuenta", description = "Rol ADMIN.")
    public void delete(@Parameter(hidden = true) @AuthenticationPrincipal AuthPrincipal principal,
                       @PathVariable long id) {
        users.deactivate(principal.userId(), id);
    }
}
