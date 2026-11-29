package vn.sakuralearn.dao;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import vn.sakuralearn.entity.UserStats;

@Repository
public interface UserStatsRepository extends JpaRepository<UserStats, UUID> {

    @Modifying
    @Query("DELETE FROM UserStats s WHERE s.userId = :userId")
    int deleteAllByUserId(@Param("userId") UUID userId);
}
