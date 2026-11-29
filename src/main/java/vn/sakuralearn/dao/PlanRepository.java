package vn.sakuralearn.dao;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import vn.sakuralearn.entity.Plan;

@Repository
public interface PlanRepository extends JpaRepository<Plan, UUID> {

    @Query("SELECT p FROM Plan p WHERE p.isActive = true ORDER BY p.sortOrder, p.code")
    List<Plan> findActivePlansOrderBySortOrderAsc();

    @Query("SELECT p FROM Plan p WHERE p.code = :code")
    Optional<Plan> findByCode(@Param("code") String code);
}
