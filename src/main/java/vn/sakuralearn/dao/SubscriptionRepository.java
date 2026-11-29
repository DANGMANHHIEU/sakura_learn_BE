package vn.sakuralearn.dao;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import vn.sakuralearn.entity.Subscription;

@Repository
public interface SubscriptionRepository extends JpaRepository<Subscription, UUID> {

    @Query("SELECT s FROM Subscription s WHERE s.userId = :userId AND s.status = 'active' AND s.endsAt > :now ORDER BY s.endsAt DESC")
    List<Subscription> findActiveSubscriptions(@Param("userId") UUID userId, @Param("now") Instant now);

    @Query("SELECT s FROM Subscription s WHERE s.userId = :userId AND s.entitlement = :entitlement AND s.status = 'active' AND s.endsAt > :now")
    Optional<Subscription> findActiveByEntitlement(@Param("userId") UUID userId, @Param("entitlement") String entitlement, @Param("now") Instant now);

    @Query("SELECT MAX(s.endsAt) FROM Subscription s WHERE s.userId = :userId AND s.entitlement = :entitlement AND s.status = 'active' AND s.endsAt > :now")
    Optional<Instant> findMaxEndsAt(@Param("userId") UUID userId, @Param("entitlement") String entitlement, @Param("now") Instant now);

    @Modifying
    @Query("UPDATE Subscription s SET s.status = 'canceled' WHERE s.userId = :userId AND s.status = 'active'")
    int cancelActiveByUser(@Param("userId") UUID userId);
}
