package vn.sakuralearn.dao;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import vn.sakuralearn.entity.Skill;

@Repository
public interface SkillRepository extends JpaRepository<Skill, UUID> {

    @Query("SELECT s FROM Skill s WHERE LOWER(s.name) = LOWER(:name)")
    Optional<Skill> findByNameIgnoreCase(@Param("name") String name);

    @Query("SELECT s FROM Skill s ORDER BY s.name")
    List<Skill> findAllOrderByNameAsc();
}
