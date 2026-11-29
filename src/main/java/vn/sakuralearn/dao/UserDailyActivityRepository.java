package vn.sakuralearn.dao;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import vn.sakuralearn.entity.UserDailyActivity;
import vn.sakuralearn.entity.UserDailyActivityId;

@Repository
public interface UserDailyActivityRepository extends JpaRepository<UserDailyActivity, UserDailyActivityId> {

    @Query("SELECT a FROM UserDailyActivity a WHERE a.userId = :userId AND a.activityDate = :date")
    Optional<UserDailyActivity> findByUserIdAndActivityDate(@Param("userId") UUID userId, @Param("date") LocalDate date);

    @Modifying
    @Query("DELETE FROM UserDailyActivity a WHERE a.userId = :userId")
    int deleteAllByUserId(@Param("userId") UUID userId);
}
