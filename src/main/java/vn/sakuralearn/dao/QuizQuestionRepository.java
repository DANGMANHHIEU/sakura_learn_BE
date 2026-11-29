package vn.sakuralearn.dao;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import vn.sakuralearn.entity.QuizQuestion;

@Repository
public interface QuizQuestionRepository extends JpaRepository<QuizQuestion, UUID> {

    @Query("SELECT q FROM QuizQuestion q WHERE q.lesson.id = :lessonId ORDER BY q.position")
    List<QuizQuestion> findByLessonIdOrderByPositionAsc(@Param("lessonId") UUID lessonId);
}
