package cl.vesper.auth;

import cl.vesper.auth.AuthDtos.AdminUserRequest;
import cl.vesper.auth.AuthDtos.ProfileRequest;
import cl.vesper.auth.AuthDtos.UserView;
import cl.vesper.exception.ApiException;
import cl.vesper.security.AuthPrincipal;
import jakarta.validation.Validator;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {
    private static final long ADMIN_MUTATION_LOCK = 0x5645535045524144L;

    private final UserRepository users;
    private final RoleRepository roles;
    private final AddressRepository addresses;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder passwords;
    private final Validator validator;
    private final JdbcTemplate jdbc;

    UserService(UserRepository users, RoleRepository roles, AddressRepository addresses,
                RefreshTokenRepository refreshTokens, PasswordEncoder passwords, Validator validator,
                JdbcTemplate jdbc) {
        this.users = users;
        this.roles = roles;
        this.addresses = addresses;
        this.refreshTokens = refreshTokens;
        this.passwords = passwords;
        this.validator = validator;
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public UserView find(long id) {
        return view(users.findById(id).orElseThrow(() -> userNotFound()));
    }

    @Transactional(readOnly = true)
    public List<UserView> list() {
        var accounts = users.findAllByOrderByIdAsc();
        Map<Long, AuthDtos.AddressView> addressByUser = new HashMap<>();
        if (!accounts.isEmpty()) {
            addresses.findByUserIdIn(accounts.stream().map(UserAccount::getId).toList())
                    .forEach(address -> addressByUser.put(address.userId(), address.view()));
        }
        return accounts.stream().map(user -> view(user, addressByUser.get(user.getId()))).toList();
    }

    @Transactional
    public UserView updateProfile(AuthPrincipal principal, ProfileRequest input) {
        UserAccount user = users.lockById(principal.userId())
                .filter(UserAccount::isActive)
                .orElseThrow(() -> userNotFound());
        String email = normalizeEmail(input.email());
        boolean changeEmail = !user.getEmail().equals(email);
        boolean changePassword = input.password() != null && !input.password().isEmpty();
        String passwordHash = null;
        if (changeEmail || changePassword) {
            if (!matches(input.currentPassword(), user.getPasswordHash(), passwords)) {
                throw ApiException.badRequest("Confirma tu contraseña actual antes de cambiar el correo o la contraseña.");
            }
            if (changeEmail) {
                ensureUniqueEmail(email, user.getId());
            }
            if (changePassword) {
                passwordHash = passwords.encode(validatePassword(input.password()));
            }
            refreshTokens.revokeOtherFamilies(user.getId(), principal.sessionId(), Instant.now());
        }
        user.updateProfile(input.name().strip(), email, optional(input.phone()), passwordHash);
        return view(user, replaceAddress(user, input.address()));
    }

    @Transactional
    public UserView createAdministered(long actorId, AdminUserRequest input) {
        requireAdminMutation(actorId);
        UserAccount user = createAccount(input.name(), input.email(), input.password(), input.role(),
                input.phone(), input.active());
        return view(user, replaceAddress(user, input.address()));
    }

    @Transactional
    public UserView updateAdministered(long actorId, long id, AdminUserRequest input) {
        requireAdminMutation(actorId);
        UserAccount user = lockUser(id);
        RoleName previousRole = user.getRole().getName();
        boolean previousActive = user.isActive();
        ensureAdminRetained(actorId, user, input.role(), input.active());

        String email = normalizeEmail(input.email());
        boolean changeEmail = !user.getEmail().equals(email);
        if (changeEmail) {
            ensureUniqueEmail(email, id);
        }
        String passwordHash = input.password() == null || input.password().isEmpty()
                ? null : passwords.encode(validatePassword(input.password()));
        user.updateProfile(input.name().strip(), email, optional(input.phone()), passwordHash);
        user.updateAccess(getRole(input.role()), input.active());

        if (previousRole != input.role() || previousActive != input.active() || passwordHash != null || changeEmail) {
            refreshTokens.revokeAll(id, Instant.now());
        }
        return view(user, replaceAddress(user, input.address()));
    }

    @Transactional
    public void deactivate(long actorId, long id) {
        requireAdminMutation(actorId);
        UserAccount user = lockUser(id);
        ensureAdminRetained(actorId, user, user.getRole().getName(), false);
        user.updateAccess(user.getRole(), false);
        refreshTokens.revokeAll(id, Instant.now());
    }

    @Transactional
    public void bootstrap(String email, String password) {
        if (email.isBlank() && password.isBlank()) {
            return;
        }
        var request = new AuthDtos.RegisterRequest("Administrador VESPER", email, password);
        if (!validator.validate(request).isEmpty()) {
            throw new IllegalStateException("Configura ADMIN_EMAIL y ADMIN_PASSWORD con valores válidos.");
        }
        lockAdminMutations();
        if (!users.existsByEmail(normalizeEmail(email))) {
            createAccount(request.name(), request.email(), request.password(), RoleName.ADMIN, null, true);
        }
    }

    UserAccount createAccount(String name, String email, String password, RoleName role,
                              String phone, boolean active) {
        String normalized = normalizeEmail(email);
        ensureUniqueEmail(normalized, null);
        return users.save(new UserAccount(name.strip(), normalized,
                passwords.encode(validatePassword(password)), getRole(role), optional(phone), active));
    }

    UserView view(UserAccount user) {
        return view(user, addresses.findByUserId(user.getId()).map(Address::view).orElse(null));
    }

    private static UserView view(UserAccount user, AuthDtos.AddressView address) {
        return new UserView(user.getId(), user.getName(), user.getEmail(), user.getRole().getName(),
                user.getPhone(), user.isActive(), address);
    }

    private AuthDtos.AddressView replaceAddress(UserAccount user, AuthDtos.AddressInput input) {
        var existing = addresses.findByUserId(user.getId());
        if (input == null) {
            existing.ifPresent(addresses::delete);
            return null;
        }
        Address address = existing.orElseGet(() -> new Address(user));
        address.replace(input);
        return addresses.save(address).view();
    }

    private void requireAdminMutation(long actorId) {
        // Serialize role changes before checking the caller and any administrator invariant.
        lockAdminMutations();
        if (users.findEffectiveRole(actorId).orElse(null) != RoleName.ADMIN) {
            throw ApiException.forbidden("Esta operación requiere una cuenta administradora activa.");
        }
    }

    private void lockAdminMutations() {
        // Serialize changes across instances without needing write privileges on the roles table.
        jdbc.query("SELECT pg_advisory_xact_lock(?)", (result, row) -> row, ADMIN_MUTATION_LOCK);
    }

    private void ensureAdminRetained(long actorId, UserAccount user, RoleName role, boolean active) {
        if (actorId == user.getId() && (role != RoleName.ADMIN || !active)) {
            throw ApiException.conflict("No puedes desactivar ni cambiar el rol de tu cuenta administradora activa.");
        }
        if (user.isActive() && user.getRole().getName() == RoleName.ADMIN && (!active || role != RoleName.ADMIN)
                && users.countByActiveTrueAndRoleName(RoleName.ADMIN) <= 1) {
            throw ApiException.conflict("VESPER debe conservar al menos un administrador activo.");
        }
    }

    private void ensureUniqueEmail(String email, Long exceptId) {
        boolean taken = exceptId == null ? users.existsByEmail(email) : users.existsByEmailAndIdNot(email, exceptId);
        if (taken) {
            throw ApiException.conflict("El correo ya está registrado.");
        }
    }

    private UserAccount lockUser(long id) {
        return users.lockById(id).orElseThrow(() -> userNotFound());
    }

    private Role getRole(RoleName role) {
        return roles.findByName(role).orElseThrow();
    }

    private static ApiException userNotFound() {
        return ApiException.notFound("El usuario no existe.");
    }

    static String normalizeEmail(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    static String optional(String input) {
        return input == null || input.isBlank() ? null : input.strip();
    }

    static boolean matches(String password, String hash, PasswordEncoder passwords) {
        return password != null && password.getBytes(StandardCharsets.UTF_8).length <= 72
                && passwords.matches(password, hash);
    }

    private static String validatePassword(String password) {
        if (password == null || password.isBlank() || password.codePointCount(0, password.length()) < 8
                || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw ApiException.badRequest("Usa una contraseña de al menos 8 caracteres y máximo 72 bytes en UTF-8.");
        }
        return password;
    }
}
