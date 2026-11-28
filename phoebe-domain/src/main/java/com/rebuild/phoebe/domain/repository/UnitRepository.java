package com.rebuild.phoebe.domain.repository;

import com.rebuild.phoebe.domain.entity.Unit;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/** Unit 仓储（Spring Data JPA）。 */
public interface UnitRepository extends JpaRepository<Unit, Long>, JpaSpecificationExecutor<Unit> {
    List<Unit> findByPlanIdOrderByIdDesc(Long planId);

    List<Unit> findByAccountIdOrderByIdDesc(Long accountId);

    List<Unit> findByPlanId(Long planId);

    long countByPlanId(Long planId);

    long countByPlanIdAndName(Long planId, String name);

    long countByPlanIdAndNameAndIdNot(Long planId, String name, Long id);
}
