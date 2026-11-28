package com.rebuild.phoebe.domain.repository;

import com.rebuild.phoebe.domain.entity.MiddlePage;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/** MiddlePage 仓储（Spring Data JPA）。 */
public interface MiddlePageRepository extends JpaRepository<MiddlePage, Long>, JpaSpecificationExecutor<MiddlePage> {
    List<MiddlePage> findByPlanIdOrderByIdAsc(Long planId);

    List<MiddlePage> findByPlanId(Long planId);

    List<MiddlePage> findByAccountIdOrderByIdDesc(Long accountId);

    List<MiddlePage> findByAccountIdAndPlanIdOrderByIdDesc(Long accountId, Long planId);

    List<MiddlePage> findByAccountIdAndOnlineVersionIdIsNotNull(Long accountId);

    long countByPlanId(Long planId);

    Optional<MiddlePage> findFirstByPlanIdAndEnabledAndOnlineVersionIdIsNotNull(Long planId, Boolean enabled);

    List<MiddlePage> findByPlanIdAndEnabledAndIdNot(Long planId, Boolean enabled, Long id);

    List<MiddlePage> findByPlanIdAndIdNot(Long planId, Long id);
}
