package cl.vesper.auth;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {
    @Query("select t.user.id from RefreshToken t where t.tokenHash = :tokenHash")
    Optional<Long> findOwnerId(String tokenHash);

    Optional<RefreshToken> findByTokenHash(String tokenHash);

    boolean existsByUserIdAndFamilyIdAndRevokedAtIsNullAndExpiresAtAfter(long userId, UUID familyId, Instant now);

    @Modifying
    @Query("update RefreshToken t set t.revokedAt = :now where t.familyId = :familyId and t.revokedAt is null")
    void revokeFamily(UUID familyId, Instant now);

    @Modifying
    @Query("update RefreshToken t set t.revokedAt = :now where t.user.id = :userId and t.revokedAt is null")
    void revokeAll(long userId, Instant now);

    @Modifying
    @Query("""
        update RefreshToken t set t.revokedAt = :now
        where t.user.id = :userId and t.familyId <> :familyId and t.revokedAt is null
        """)
    void revokeOtherFamilies(long userId, UUID familyId, Instant now);
}
