package vn.sakuralearn.dao;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;
import vn.sakuralearn.entity.JlptLevelEntity;

@Repository
public interface JlptLevelRepository extends JpaRepository<JlptLevelEntity, String> {

    @Query("SELECT j FROM JlptLevelEntity j ORDER BY j.sortOrder")
    List<JlptLevelEntity> findAllOrderBySortOrderAsc();
}
