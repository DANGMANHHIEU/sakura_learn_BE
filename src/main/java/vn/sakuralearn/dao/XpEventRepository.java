package vn.sakuralearn.dao;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import vn.sakuralearn.entity.XpEvent;

@Repository
public interface XpEventRepository extends JpaRepository<XpEvent, UUID> {

    @Query("SELECT COUNT(x) > 0 FROM XpEvent x WHERE x.userId = :userId AND x.source = :source AND x.sourceRef = :sourceRef")
    boolean existsByEvent(@Param("userId") UUID userId, @Param("source") String source, @Param("sourceRef") UUID sourceRef);
}
