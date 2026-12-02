package cl.vesper.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class OpenApiConfig {
    @Bean
    OpenAPI vesperApi() {
        return new OpenAPI()
            .info(new Info().title("VESPER API").version("1.0.0")
                .description("API de la tienda VESPER. El pago y el comprobante son simulaciones académicas. "
                    + "Los endpoints de sesión requieren X-Vesper-CSRF: 1. "
                    + "Usa Authorize con el accessToken obtenido en el login."))
            .servers(List.of(new Server().url("/")))
            .components(new Components().addSecuritySchemes("bearerAuth", new SecurityScheme()
                .type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")));
    }
}
