package cl.vesper.auth;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

interface AddressRepository extends JpaRepository<Address, Long> {
    Optional<Address> findByUserId(long userId);

    List<Address> findByUserIdIn(Collection<Long> userIds);
}
