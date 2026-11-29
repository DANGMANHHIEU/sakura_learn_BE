package vn.sakuralearn.dao;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import vn.sakuralearn.entity.GrammarPattern;

@Repository
public interface GrammarRepository extends JpaRepository<GrammarPattern, UUID> {

    @Query("SELECT g FROM GrammarPattern g WHERE g.lesson.id = :lessonId ORDER BY g.position")
    List<GrammarPattern> findByLessonIdOrderByPositionAsc(@Param("lessonId") UUID lessonId);
}
