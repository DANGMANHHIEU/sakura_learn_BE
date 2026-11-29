package vn.sakuralearn.dao;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import vn.sakuralearn.entity.UserSetting;

@Repository
public interface UserSettingRepository extends JpaRepository<UserSetting, UUID> {

    @Modifying
    @Query("DELETE FROM UserSetting s WHERE s.userId = :userId")
    int deleteAllByUserId(@Param("userId") UUID userId);
}
