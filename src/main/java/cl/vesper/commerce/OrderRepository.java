package cl.vesper.commerce;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface OrderRepository extends JpaRepository<ShopOrder, UUID> {
    List<ShopOrder> findByUserIdOrderByCreatedAtDescIdDesc(Long userId);

    List<ShopOrder> findAllByOrderByCreatedAtDescIdDesc();

    List<ShopOrder> findTop5ByOrderByCreatedAtDescIdDesc();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select ord from ShopOrder ord where ord.id = :id")
    Optional<ShopOrder> findByIdForUpdate(@Param("id") UUID id);
}
