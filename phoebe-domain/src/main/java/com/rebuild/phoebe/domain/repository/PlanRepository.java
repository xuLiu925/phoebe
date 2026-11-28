package com.rebuild.phoebe.domain.repository;

import com.rebuild.phoebe.domain.entity.Plan;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/** Plan 仓储（Spring Data JPA）。 */
public interface PlanRepository extends JpaRepository<Plan, Long>, JpaSpecificationExecutor<Plan> {
    List<Plan> findByAccountIdOrderByIdDesc(Long accountId);

    long countByAccountId(Long accountId);

    long countByAccountIdAndName(Long accountId, String name);

    long countByAccountIdAndNameAndIdNot(Long accountId, String name, Long id);
}
