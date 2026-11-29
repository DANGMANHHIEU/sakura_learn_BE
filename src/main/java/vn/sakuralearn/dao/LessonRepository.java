package vn.sakuralearn.dao;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import vn.sakuralearn.entity.JlptLevel;
import vn.sakuralearn.entity.Lesson;
import vn.sakuralearn.entity.PublishStatus;

@Repository
public interface LessonRepository extends JpaRepository<Lesson, UUID> {

    @Query("SELECT l FROM Lesson l WHERE l.level = :level AND l.status = :status ORDER BY l.sortOrder, l.id")
    List<Lesson> findByLevelAndStatusOrderBySortOrderAsc(@Param("level") JlptLevel level, @Param("status") PublishStatus status);

    @Query("SELECT l FROM Lesson l WHERE l.id = :id AND l.status = 'published'")
    Optional<Lesson> findPublishedById(@Param("id") UUID id);

    @Query("SELECT COUNT(l) FROM Lesson l WHERE l.status = :status")
    long countByStatus(@Param("status") PublishStatus status);

    @Query("SELECT COALESCE(MAX(l.sortOrder), 0) + 1 FROM Lesson l WHERE l.level = :level")
    int getNextSortOrder(@Param("level") JlptLevel level);

    @Query("SELECT COUNT(l) > 0 FROM Lesson l WHERE l.level = :level AND l.status = 'published' AND l.accessTier <> 'free'")
    boolean hasNonFreePublished(@Param("level") JlptLevel level);

    @Query("SELECT l.id FROM Lesson l WHERE l.level = :level AND l.deletedAt IS NULL ORDER BY l.sortOrder, l.id")
    List<UUID> findLessonIdsByLevel(@Param("level") JlptLevel level);

    @Query("SELECT l.id FROM Lesson l WHERE l.deletedAt IS NULL ORDER BY l.level, l.sortOrder, l.id")
    List<UUID> findAllLessonIdsOrdered();
}
