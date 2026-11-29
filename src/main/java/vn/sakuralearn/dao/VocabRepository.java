package vn.sakuralearn.dao;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import vn.sakuralearn.entity.JlptLevel;
import vn.sakuralearn.entity.VocabItem;

@Repository
public interface VocabRepository extends JpaRepository<VocabItem, UUID> {

    @Query("SELECT v FROM VocabItem v WHERE v.lesson.id = :lessonId ORDER BY v.position")
    List<VocabItem> findByLessonIdOrderByPositionAsc(@Param("lessonId") UUID lessonId);

    @Query("SELECT v FROM VocabItem v JOIN v.lesson l WHERE l.level = :level AND l.status = 'published' ORDER BY l.sortOrder, v.position")
    List<VocabItem> findPublishedByLevel(@Param("level") JlptLevel level);
}
