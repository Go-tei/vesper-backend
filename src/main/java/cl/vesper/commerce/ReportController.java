package cl.vesper.commerce;

import cl.vesper.commerce.CommerceModels.Dashboard;
import cl.vesper.commerce.CommerceModels.SalesReport;
import cl.vesper.commerce.CommerceModels.StockReport;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin")
@Tag(name = "Reportes")
@SecurityRequirement(name = "bearerAuth")
public class ReportController {
    private final ReportService reports;

    public ReportController(ReportService reports) {
        this.reports = reports;
    }

    @GetMapping("/reports/sales")
    @Operation(summary = "Resume ventas aprobadas y unidades vendidas (ADMIN)")
    SalesReport sales() {
        return reports.sales();
    }

    @GetMapping("/reports/stock")
    @Operation(summary = "Consulta inventario por categoría y stock crítico de hasta cinco unidades (ADMIN)")
    StockReport stock() {
        return reports.stock();
    }

    @GetMapping("/dashboard")
    @Operation(summary = "Consulta los totales y pedidos recientes del panel (ADMIN)")
    Dashboard dashboard() {
        return reports.dashboard();
    }
}
