package cl.vesper.commerce;

import cl.vesper.catalog.ProductRepository;
import cl.vesper.catalog.ProductView;
import cl.vesper.commerce.CommerceModels.CategoryStock;
import cl.vesper.commerce.CommerceModels.Dashboard;
import cl.vesper.commerce.CommerceModels.ProductSales;
import cl.vesper.commerce.CommerceModels.SalesReport;
import cl.vesper.commerce.CommerceModels.StockReport;
import java.math.BigDecimal;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReportService {
    private static final int CRITICAL_STOCK = 5;

    private final JdbcTemplate jdbc;
    private final OrderRepository orders;
    private final ProductRepository products;

    public ReportService(JdbcTemplate jdbc, OrderRepository orders, ProductRepository products) {
        this.jdbc = jdbc;
        this.orders = orders;
        this.products = products;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public SalesReport sales() {
        SalesTotals totals = salesTotals();
        var byProduct = jdbc.query("""
                SELECT oi.product_id, p.name AS product_name,
                       SUM(oi.quantity) AS units_sold, SUM(oi.subtotal) AS total_sales
                FROM order_items AS oi
                JOIN orders AS o ON o.id = oi.order_id
                JOIN products AS p ON p.id = oi.product_id
                WHERE o.payment_status = 'APPROVED'
                GROUP BY oi.product_id, p.name
                ORDER BY units_sold DESC, oi.product_id
                """, (rs, row) -> new ProductSales(rs.getLong("product_id"), rs.getString("product_name"),
                        rs.getLong("units_sold"), rs.getBigDecimal("total_sales")));
        long unitsSold = byProduct.stream().mapToLong(ProductSales::unitsSold).sum();
        return new SalesReport(totals.orderCount(), totals.totalSales(), unitsSold, byProduct);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public StockReport stock() {
        var criticalProducts = products.findByActiveTrueAndStockLessThanEqualOrderByStockAscIdAsc(CRITICAL_STOCK)
                .stream().map(ProductView::from).toList();
        var categories = jdbc.query("""
                SELECT c.id AS category_id, c.name AS category_name, COUNT(p.id) AS product_count,
                       COALESCE(SUM(p.stock), 0) AS units_in_stock
                FROM categories AS c
                LEFT JOIN products AS p ON p.category_id = c.id AND p.active
                WHERE c.active
                GROUP BY c.id, c.name
                ORDER BY c.name, c.id
                """, (rs, row) -> new CategoryStock(rs.getLong("category_id"), rs.getString("category_name"),
                        rs.getLong("product_count"), rs.getLong("units_in_stock")));
        return new StockReport(criticalProducts, categories);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Dashboard dashboard() {
        SalesTotals totals = salesTotals();
        var recentOrders = orders.findTop5ByOrderByCreatedAtDescIdDesc().stream().map(ShopOrder::toView).toList();
        long productCount = jdbc.queryForObject("SELECT COUNT(*) FROM products WHERE active", Long.class);
        long userCount = jdbc.queryForObject("SELECT COUNT(*) FROM users WHERE active", Long.class);
        long criticalCount = jdbc.queryForObject("SELECT COUNT(*) FROM products WHERE active AND stock <= ?",
                Long.class, CRITICAL_STOCK);
        return new Dashboard(productCount, userCount, totals.orderCount(), totals.totalSales(), recentOrders, criticalCount);
    }

    private SalesTotals salesTotals() {
        return jdbc.queryForObject("""
                SELECT COUNT(*) AS order_count, COALESCE(SUM(total), 0) AS total_sales
                FROM orders WHERE payment_status = 'APPROVED'
                """, (rs, row) -> new SalesTotals(rs.getLong("order_count"), rs.getBigDecimal("total_sales")));
    }

    private record SalesTotals(long orderCount, BigDecimal totalSales) {}
}
