package cl.vesper.catalog;

import java.util.Map;
import java.util.UUID;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "app.jwt.secret=vesper-catalog-integration-test-signing-key",
        "app.receipt.secret=vesper-catalog-integration-test-receipt-key",
        "app.admin.email=",
        "app.admin.password="
})
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "VESPER_TEST_DB_URL", matches = ".+")
@Transactional
class CatalogContactIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("VESPER_TEST_DB_URL"));
        registry.add("spring.datasource.username", () -> System.getenv("VESPER_TEST_DB_USER"));
        registry.add("spring.datasource.password", () -> System.getenv("VESPER_TEST_DB_PASSWORD"));
    }

    @Test
    void servesSeededCatalogAndFiltersWithRealPostgres() throws Exception {
        mvc.perform(get("/api/products/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Polerón The Sopranos Noir"))
                .andExpect(jsonPath("$.price").value(42990))
                .andExpect(jsonPath("$.imageUrl").value("assets/img/sopranos-hoodie-real.png"));

        mvc.perform(get("/api/products").param("q", "Twin Peaks")
                        .param("category", "polera").param("offers", "true").param("available", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", hasItem(2)))
                .andExpect(jsonPath("$[0].effectivePrice").value(21592));

        mvc.perform(get("/api/products").param("q", "Twin Peaks").param("offers", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", not(hasItem(2))));
    }

    @Test
    void administratorCanManageProductsAndCategories() throws Exception {
        long categoryId = createCategory("Categoría " + UUID.randomUUID());
        MvcResult response = mvc.perform(post("/api/products").with(user("admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content(productBody(categoryId, "Prenda de prueba", 2)))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.categoryId").value(categoryId))
                .andExpect(jsonPath("$.effectivePrice").value(7992))
                .andReturn();
        long productId = id(response);

        mvc.perform(put("/api/categories/{id}", categoryId).with(user("admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("name", "Edición " + UUID.randomUUID()))))
                .andExpect(status().isOk());

        mvc.perform(put("/api/products/{id}", productId).with(user("admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content(productBody(categoryId, "Prenda editada", 0)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Prenda editada"))
                .andExpect(jsonPath("$.stock").value(0));

        mvc.perform(get("/api/products").param("categoryId", Long.toString(categoryId))
                        .param("available", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(productId));

        mvc.perform(delete("/api/products/{id}", productId).with(user("admin").roles("ADMIN")))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/products/{id}", productId)).andExpect(status().isNotFound());

        mvc.perform(delete("/api/categories/{id}", categoryId).with(user("admin").roles("ADMIN")))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/categories/{id}", categoryId)).andExpect(status().isNotFound());
    }

    @Test
    void rejectsCategoryDeletionWhileAnActiveProductReferencesIt() throws Exception {
        mvc.perform(delete("/api/categories/1").with(user("admin").roles("ADMIN")))
                .andExpect(status().isConflict());
    }

    @Test
    void rejectsDuplicateCategoryNamesIgnoringCase() throws Exception {
        mvc.perform(post("/api/categories").with(user("admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"name":" polera "}
                                """))
                .andExpect(status().isConflict());
    }

    @Test
    void enforcesRoleAndRejectsFractionalStock() throws Exception {
        mvc.perform(post("/api/products").contentType(MediaType.APPLICATION_JSON)
                        .content(productBody(1, "Prenda", 2)))
                .andExpect(status().isUnauthorized());

        mvc.perform(post("/api/products").with(user("customer").roles("CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON).content(productBody(1, "Prenda", 2)))
                .andExpect(status().isForbidden());

        mvc.perform(post("/api/products").with(user("admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content(productBody(1, "Prenda", 2.5)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void storesContactAndLimitsInboxToAdministrators() throws Exception {
        MvcResult response = mvc.perform(post("/api/contact").contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"Camila Pérez","email":"camila@example.com","subject":"Tallas y stock",
                         "message":"¿Cuándo llegará más stock de esta polera?"}
                        """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("NEW"))
                .andExpect(jsonPath("$.email").doesNotExist())
                .andReturn();
        long id = id(response);

        mvc.perform(get("/api/admin/contact").with(user("customer").roles("CUSTOMER")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/contact").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", hasItem((int) id)));
        mvc.perform(patch("/api/admin/contact/{id}/status", id).with(user("admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"status":"RESOLVED"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"))
                .andExpect(jsonPath("$.email").value("camila@example.com"));
    }

    @Test
    void rejectsInvalidContactDetails() throws Exception {
        mvc.perform(post("/api/contact").contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"X","email":"no-es-correo","subject":"","message":"Hola"}
                        """))
                .andExpect(status().isBadRequest());
    }

    private long createCategory(String name) throws Exception {
        return id(mvc.perform(post("/api/categories").with(user("admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("name", name))))
                .andExpect(status().isCreated())
                .andReturn());
    }

    private long id(MvcResult response) throws Exception {
        return json.readTree(response.getResponse().getContentAsByteArray()).get("id").asLong();
    }

    private String productBody(long categoryId, String name, Number stock) throws Exception {
        return json.writeValueAsString(Map.of(
                "categoryId", categoryId,
                "name", name,
                "description", "Prenda gráfica utilizada para verificar el catálogo.",
                "price", 9990,
                "discount", 20,
                "stock", stock,
                "imageUrl", "assets/img/psycho-tee-real.png"
        ));
    }
}
