package cl.vesper.shipping;

import cl.vesper.shipping.StarkenClient.Cities;
import cl.vesper.shipping.StarkenClient.Quote;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/shipping/starken")
@Tag(name = "Envíos Starken")
class StarkenController {
    private final StarkenClient starken;

    StarkenController(StarkenClient starken) {
        this.starken = starken;
    }

    @GetMapping("/cities")
    @Operation(summary = "Lista las ciudades de origen y destino informadas por Starken")
    Cities cities() {
        return starken.cities();
    }

    @PostMapping("/quote")
    @Operation(summary = "Consulta cobertura, tarifas y plazos estimados entre ciudades",
            description = "La cotización usa las dimensiones en centímetros y el peso en kilogramos. "
                    + "Una lista vacía indica que no hay tarifas disponibles para la consulta.")
    List<Quote> quote(@Valid @RequestBody StarkenQuoteRequest request) {
        return starken.quote(request);
    }
}
