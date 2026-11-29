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
import vn.sakuralearn.entity.UserCardProgress;
import vn.sakuralearn.entity.UserCardProgressId;

@Repository
public interface UserCardProgressRepository extends JpaRepository<UserCardProgress, UserCardProgressId> {

    @Query("SELECT p FROM UserCardProgress p WHERE p.userId = :userId AND p.orphanedAt IS NULL")
    List<UserCardProgress> findAllByUserId(@Param("userId") UUID userId);

    @Query("SELECT p FROM UserCardProgress p WHERE p.userId = :userId AND p.vocabId = :vocabId")
    Optional<UserCardProgress> findByUserIdAndVocabId(@Param("userId") UUID userId, @Param("vocabId") UUID vocabId);

    @Query("SELECT DISTINCT p.vocabId FROM UserCardProgress p WHERE p.vocabId > :after ORDER BY p.vocabId ASC")
    List<UUID> findDistinctVocabIdsAfter(@Param("after") UUID after, Pageable pageable);

    @Modifying
    @Query("UPDATE UserCardProgress p SET p.orphanedAt = :now WHERE p.vocabId IN :ids AND p.orphanedAt IS NULL")
    int markOrphaned(@Param("ids") Collection<UUID> ids, @Param("now") Instant now);

    @Modifying
    @Query("UPDATE UserCardProgress p SET p.orphanedAt = NULL WHERE p.vocabId IN :ids AND p.orphanedAt IS NOT NULL")
    int unmarkOrphaned(@Param("ids") Collection<UUID> ids);

    @Modifying
    @Query("DELETE FROM UserCardProgress p WHERE p.orphanedAt < :cutoff")
    int deleteOrphanedBefore(@Param("cutoff") Instant cutoff);

    @Modifying
    @Query("DELETE FROM UserCardProgress p WHERE p.userId = :userId")
    int deleteAllByUserId(@Param("userId") UUID userId);
}
