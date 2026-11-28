package com.rebuild.phoebe.domain.repository;

import com.rebuild.phoebe.domain.entity.BudgetLimitLog;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/** BudgetLimitLog 仓储（Spring Data JPA）。 */
public interface BudgetLimitLogRepository extends JpaRepository<BudgetLimitLog, Long>, JpaSpecificationExecutor<BudgetLimitLog> {
    boolean existsByPlanIdAndLimitDate(Long planId, LocalDate limitDate);

    List<BudgetLimitLog> findByPlanId(Long planId);
}
