package vn.sakuralearn.dao;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import vn.sakuralearn.entity.UserLessonProgress;
import vn.sakuralearn.entity.UserLessonProgressId;

@Repository
public interface UserLessonProgressRepository extends JpaRepository<UserLessonProgress, UserLessonProgressId> {

    @Query("SELECT p.lessonId FROM UserLessonProgress p WHERE p.userId = :userId AND p.orphanedAt IS NULL ORDER BY p.completedAt")
    List<UUID> findCompletedLessonIds(@Param("userId") UUID userId);

    @Query("SELECT p FROM UserLessonProgress p WHERE p.userId = :userId AND p.lessonId = :lessonId")
    Optional<UserLessonProgress> findByUserIdAndLessonId(@Param("userId") UUID userId, @Param("lessonId") UUID lessonId);

    @Query("SELECT DISTINCT p.lessonId FROM UserLessonProgress p WHERE p.lessonId > :after ORDER BY p.lessonId ASC")
    List<UUID> findDistinctLessonIdsAfter(@Param("after") UUID after, Pageable pageable);

    @Modifying
    @Query("UPDATE UserLessonProgress p SET p.orphanedAt = :now WHERE p.lessonId IN :ids AND p.orphanedAt IS NULL")
    int markOrphaned(@Param("ids") Collection<UUID> ids, @Param("now") Instant now);

    @Modifying
    @Query("UPDATE UserLessonProgress p SET p.orphanedAt = NULL WHERE p.lessonId IN :ids AND p.orphanedAt IS NOT NULL")
    int unmarkOrphaned(@Param("ids") Collection<UUID> ids);

    @Modifying
    @Query("DELETE FROM UserLessonProgress p WHERE p.orphanedAt < :cutoff")
    int deleteOrphanedBefore(@Param("cutoff") Instant cutoff);

    @Modifying
    @Query("DELETE FROM UserLessonProgress p WHERE p.userId = :userId AND p.lessonId = :lessonId")
    int deleteProgress(@Param("userId") UUID userId, @Param("lessonId") UUID lessonId);

    @Modifying
    @Query("DELETE FROM UserLessonProgress p WHERE p.userId = :userId")
    int deleteAllByUserId(@Param("userId") UUID userId);
}
