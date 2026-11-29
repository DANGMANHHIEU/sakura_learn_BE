package vn.sakuralearn.dao;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import vn.sakuralearn.entity.QuizAttempt;

@Repository
public interface QuizAttemptRepository extends JpaRepository<QuizAttempt, UUID> {

    @Query("SELECT DISTINCT q.questionId FROM QuizAttempt q WHERE q.questionId > :after ORDER BY q.questionId ASC")
    List<UUID> findDistinctQuestionIdsAfter(@Param("after") UUID after, Pageable pageable);

    @Modifying
    @Query("UPDATE QuizAttempt q SET q.orphanedAt = :now WHERE q.questionId IN :ids AND q.orphanedAt IS NULL")
    int markOrphaned(@Param("ids") Collection<UUID> ids, @Param("now") Instant now);

    @Modifying
    @Query("UPDATE QuizAttempt q SET q.orphanedAt = NULL WHERE q.questionId IN :ids AND q.orphanedAt IS NOT NULL")
    int unmarkOrphaned(@Param("ids") Collection<UUID> ids);

    @Modifying
    @Query("DELETE FROM QuizAttempt q WHERE q.orphanedAt < :cutoff")
    int deleteOrphanedBefore(@Param("cutoff") Instant cutoff);

    @Modifying
    @Query("DELETE FROM QuizAttempt q WHERE q.userId = :userId")
    int deleteAllByUserId(@Param("userId") UUID userId);
}
