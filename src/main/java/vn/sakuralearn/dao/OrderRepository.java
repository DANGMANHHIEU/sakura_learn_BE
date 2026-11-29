package vn.sakuralearn.dao;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import vn.sakuralearn.entity.Order;

@Repository
public interface OrderRepository extends JpaRepository<Order, UUID> {

    @Query("SELECT o FROM Order o WHERE o.userId = :userId ORDER BY o.createdAt DESC")
    List<Order> findByUserIdOrderByCreatedAtDesc(@Param("userId") UUID userId);

    @Query("SELECT o FROM Order o WHERE o.transferContent = :transferContent")
    Optional<Order> findByTransferContent(@Param("transferContent") String transferContent);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM Order o WHERE o.transferContent = :transferContent")
    Optional<Order> findByTransferContentForUpdate(@Param("transferContent") String transferContent);

    @Query("SELECT o FROM Order o WHERE o.userId = :userId AND o.planId = :planId AND o.status = 'pending'")
    Optional<Order> findPendingByUserAndPlan(@Param("userId") UUID userId, @Param("planId") UUID planId);

    @Query("SELECT o FROM Order o WHERE o.id = :id AND o.userId = :userId")
    Optional<Order> findByIdAndUserId(@Param("id") UUID id, @Param("userId") UUID userId);

    @Query("SELECT COUNT(o) FROM Order o WHERE o.userId = :userId AND o.createdAt > :since")
    int countRecentOrders(@Param("userId") UUID userId, @Param("since") Instant since);

    @Modifying
    @Query("UPDATE Order o SET o.status = 'expired' WHERE o.userId = :userId AND o.planId = :planId AND o.status = 'pending' AND o.expiresAt <= :now")
    int markExpired(@Param("userId") UUID userId, @Param("planId") UUID planId, @Param("now") Instant now);

    @Modifying
    @Query("UPDATE Order o SET o.status = 'expired' WHERE o.status = 'pending' AND o.expiresAt < :now")
    int expirePendingOrders(@Param("now") Instant now);
}
