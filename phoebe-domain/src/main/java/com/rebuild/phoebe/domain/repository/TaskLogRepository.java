package com.rebuild.phoebe.domain.repository;

import com.rebuild.phoebe.domain.entity.TaskLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/** TaskLog 仓储（Spring Data JPA）。 */
public interface TaskLogRepository extends JpaRepository<TaskLog, Long>, JpaSpecificationExecutor<TaskLog> {
}
