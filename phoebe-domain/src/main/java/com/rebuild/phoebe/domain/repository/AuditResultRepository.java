package com.rebuild.phoebe.domain.repository;

import com.rebuild.phoebe.domain.entity.AuditResult;
import com.rebuild.phoebe.domain.enums.AuditTargetType;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/** AuditResult 仓储（Spring Data JPA）。 */
public interface AuditResultRepository extends JpaRepository<AuditResult, Long>, JpaSpecificationExecutor<AuditResult> {
    List<AuditResult> findByCompletedOrderByIdAsc(Integer completed);

    List<AuditResult> findByMaterialTypeAndMaterialIdAndCompleted(AuditTargetType materialType, Long materialId, Integer completed);

    List<AuditResult> findTop100ByOrderByIdDesc();
}
