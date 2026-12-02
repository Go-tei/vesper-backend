package cl.vesper.catalog;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProductRepository extends JpaRepository<Product, Long> {
    @Query("""
            select p from Product p join fetch p.category c
            where p.active = true and c.active = true
              and (:categoryId = 0 or c.id = :categoryId)
              and (:category = '' or lower(c.name) = :category or lower(c.slug) = :category)
              and (:term = '' or locate(:term, lower(p.name)) > 0
                              or locate(:term, lower(p.description)) > 0)
              and (:anyStock = true or (:available = true and p.stock > 0)
                                    or (:available = false and p.stock = 0))
              and (:anyDiscount = true or (:offers = true and p.discount > 0)
                                       or (:offers = false and p.discount = 0))
            order by p.id
            """)
    List<Product> findPublicProducts(
            @Param("term") String term,
            @Param("categoryId") long categoryId,
            @Param("category") String category,
            @Param("anyStock") boolean anyStock,
            @Param("available") boolean available,
            @Param("anyDiscount") boolean anyDiscount,
            @Param("offers") boolean offers
    );

    @EntityGraph(attributePaths = "category")
    List<Product> findByActiveTrueOrderByIdAsc();

    @EntityGraph(attributePaths = "category")
    List<Product> findByActiveTrueAndStockLessThanEqualOrderByStockAscIdAsc(int threshold);

    @Query("""
            select p from Product p join fetch p.category c
            where p.id = :id and p.active = true and c.active = true
            """)
    Optional<Product> findPublicById(@Param("id") long id);

    boolean existsByCategoryIdAndActiveTrue(long categoryId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Product p where p.id in :ids order by p.id")
    List<Product> findAllByIdForUpdate(@Param("ids") Collection<Long> ids);
}
