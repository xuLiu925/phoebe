package com.rebuild.phoebe.domain.repository;

import com.rebuild.phoebe.domain.entity.AuditTask;
import com.rebuild.phoebe.domain.enums.AuditStatus;
import com.rebuild.phoebe.domain.enums.AuditTargetType;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/** AuditTask 仓储（Spring Data JPA）。 */
public interface AuditTaskRepository extends JpaRepository<AuditTask, Long>, JpaSpecificationExecutor<AuditTask> {
    List<AuditTask> findByTargetTypeAndTargetIdAndStatus(AuditTargetType targetType, Long targetId, AuditStatus status);
}
