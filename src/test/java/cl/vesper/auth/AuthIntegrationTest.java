package cl.vesper.auth;

import static cl.vesper.security.SecurityConfig.CSRF_HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "VESPER_TEST_DB_URL", matches = ".+")
class AuthIntegrationTest {
    private static final String ALLOWED_ORIGIN = "https://vesper.example.test";
    private static final String ADMIN_EMAIL = randomEmail();
    private static final String PASSWORD = "fixture-" + UUID.randomUUID();
    private static final String COOKIE = "vesper_refresh";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("VESPER_TEST_DB_URL"));
        registry.add("spring.datasource.username", () -> System.getenv("VESPER_TEST_DB_USER"));
        registry.add("spring.datasource.password", () -> System.getenv("VESPER_TEST_DB_PASSWORD"));
        registry.add("app.jwt.secret", () -> PASSWORD);
        registry.add("app.receipt.secret", () -> PASSWORD);
        registry.add("app.admin.email", () -> ADMIN_EMAIL);
        registry.add("app.admin.password", () -> PASSWORD);
        registry.add("app.cookie.secure", () -> true);
        registry.add("app.cors.allowed-origins", () -> ALLOWED_ORIGIN);
    }

    @Test
    void registersCustomerAndChecksBcryptDuplicateLoginAndAdminRestriction() throws Exception {
        String email = randomEmail();
        var response = register(email);
        String accessToken = accessToken(response);

        assertThat(response.getResponse().getHeader(HttpHeaders.SET_COOKIE))
                .contains("Path=/api/auth", "Max-Age=", "HttpOnly", "Secure", "SameSite=Lax");
        assertThat(jdbc.queryForObject("select password_hash from vesper.users where email = ?", String.class, email))
                .startsWith("$2a$").isNotEqualTo(PASSWORD);

        mvc.perform(post("/api/auth/register").header(CSRF_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON).content(registration(email.toUpperCase(java.util.Locale.ROOT))))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/auth/login").header(CSRF_HEADER, "1").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", email, "password", "incorrecto"))))
                .andExpect(status().isUnauthorized());
        login(email);
        mvc.perform(get("/api/users")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/users").header(HttpHeaders.AUTHORIZATION, bearer(accessToken)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, bearer(accessToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.email").value(email));
    }

    @Test
    void rotatesRefreshTokensAndRevokesFamilyOnReplay() throws Exception {
        var initial = register(randomEmail());
        var rotated = mvc.perform(post("/api/auth/refresh").header(CSRF_HEADER, "1").cookie(refreshCookie(initial)))
                .andExpect(status().isOk()).andReturn();
        assertThat(refreshCookie(initial).getValue()).isNotEqualTo(refreshCookie(rotated).getValue());
        assertThat(accessToken(initial)).isNotEqualTo(accessToken(rotated));

        mvc.perform(post("/api/auth/refresh").header(CSRF_HEADER, "1").cookie(refreshCookie(initial)))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/refresh").header(CSRF_HEADER, "1").cookie(refreshCookie(rotated)))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, bearer(accessToken(rotated))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void checksCookieCsrfAndRevokesAccessImmediatelyAtLogout() throws Exception {
        var session = register(randomEmail());
        var cookie = refreshCookie(session);
        mvc.perform(post("/api/auth/refresh").cookie(cookie)).andExpect(status().isForbidden());
        mvc.perform(post("/api/auth/refresh").header(CSRF_HEADER, "1").header(HttpHeaders.ORIGIN, "https://another.example.test")
                        .cookie(cookie))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/auth/logout").header(CSRF_HEADER, "1").header(HttpHeaders.ORIGIN, ALLOWED_ORIGIN).cookie(cookie))
                .andExpect(status().isNoContent()).andExpect(header().string(HttpHeaders.SET_COOKIE,
                        org.hamcrest.Matchers.containsString("Max-Age=0")));
        mvc.perform(get("/api/users/me").header(HttpHeaders.AUTHORIZATION, bearer(accessToken(session))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void checksOwnershipOfProfileAndProtectsActiveAdministrator() throws Exception {
        String email = randomEmail();
        var customer = register(email);
        String customerAuth = bearer(accessToken(customer));
        var administrator = login(ADMIN_EMAIL);
        String adminAuth = bearer(accessToken(administrator));
        long adminId = json.readTree(administrator.getResponse().getContentAsString()).at("/user/id").asLong();
        mvc.perform(get("/api/users/" + adminId).header(HttpHeaders.AUTHORIZATION, customerAuth))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/users/" + adminId).header(HttpHeaders.AUTHORIZATION, adminAuth))
                .andExpect(status().isConflict());

        String changedEmail = randomEmail();
        var profile = Map.<String, Object>of("name", "Nombre actualizado", "email", changedEmail,
                "address", Map.of("street", "Calle Ejemplo", "number", "5", "commune", "Santiago", "region", "RM"));
        mvc.perform(put("/api/users/me").header(HttpHeaders.AUTHORIZATION, customerAuth)
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(profile)))
                .andExpect(status().isBadRequest());
        var verified = new java.util.HashMap<>(profile);
        verified.put("currentPassword", PASSWORD);
        mvc.perform(put("/api/users/me").header(HttpHeaders.AUTHORIZATION, customerAuth)
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(verified)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.email").value(changedEmail))
                .andExpect(jsonPath("$.address.commune").value("Santiago"));
        mvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, customerAuth))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Nombre actualizado"));
    }

    @Test
    void administersUsersAndInvalidatesSessionsAfterRoleOrStatusChanges() throws Exception {
        String email = randomEmail();
        String adminAuth = bearer(accessToken(login(ADMIN_EMAIL)));
        var created = mvc.perform(post("/api/users").header(HttpHeaders.AUTHORIZATION, adminAuth)
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of(
                                "name", "Cuenta para mantenimiento", "email", email, "password", PASSWORD,
                                "role", "CUSTOMER", "active", true))))
                .andExpect(status().isCreated()).andReturn();
        long id = json.readTree(created.getResponse().getContentAsString()).get("id").asLong();
        mvc.perform(get("/api/users/" + id).header(HttpHeaders.AUTHORIZATION, adminAuth))
                .andExpect(status().isOk()).andExpect(jsonPath("$.email").value(email));

        String oldAccess = bearer(accessToken(login(email)));
        mvc.perform(put("/api/users/" + id).header(HttpHeaders.AUTHORIZATION, adminAuth)
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of(
                                "name", "Cuenta con permisos", "email", email, "role", "ADMIN", "active", true))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("ADMIN"));
        mvc.perform(get("/api/users").header(HttpHeaders.AUTHORIZATION, oldAccess))
                .andExpect(status().isUnauthorized());

        String elevatedAccess = bearer(accessToken(login(email)));
        mvc.perform(get("/api/users").header(HttpHeaders.AUTHORIZATION, elevatedAccess))
                .andExpect(status().isOk());
        mvc.perform(delete("/api/users/" + id).header(HttpHeaders.AUTHORIZATION, adminAuth))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/users/" + id).header(HttpHeaders.AUTHORIZATION, adminAuth))
                .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(false));
        mvc.perform(get("/api/users").header(HttpHeaders.AUTHORIZATION, elevatedAccess))
                .andExpect(status().isUnauthorized());
    }

    private MvcResult register(String email) throws Exception {
        return mvc.perform(post("/api/auth/register").header(CSRF_HEADER, "1").header(HttpHeaders.ORIGIN, ALLOWED_ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON).content(registration(email)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.user.role").value("CUSTOMER"))
                .andExpect(jsonPath("$.user.passwordHash").doesNotExist()).andReturn();
    }

    private MvcResult login(String email) throws Exception {
        return mvc.perform(post("/api/auth/login").header(CSRF_HEADER, "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", email, "password", PASSWORD))))
                .andExpect(status().isOk()).andReturn();
    }

    private String registration(String email) throws Exception {
        return json.writeValueAsString(Map.of("name", "Cliente de prueba", "email", email,
                "password", PASSWORD, "role", "ADMIN"));
    }

    private String accessToken(MvcResult result) throws Exception {
        return json.readTree(result.getResponse().getContentAsString()).get("accessToken").asText();
    }

    private static Cookie refreshCookie(MvcResult result) {
        String setCookie = result.getResponse().getHeader(HttpHeaders.SET_COOKIE);
        String cookieValue = setCookie.substring(COOKIE.length() + 1, setCookie.indexOf(';'));
        return new Cookie(COOKIE, cookieValue);
    }

    private static String bearer(String token) {
        return "Bearer " + token;
    }

    private static String randomEmail() {
        return UUID.randomUUID() + "@example.test";
    }
}
