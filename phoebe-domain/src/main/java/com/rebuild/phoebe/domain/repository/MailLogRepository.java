package com.rebuild.phoebe.domain.repository;

import com.rebuild.phoebe.domain.entity.MailLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/** MailLog 仓储（Spring Data JPA）。 */
public interface MailLogRepository extends JpaRepository<MailLog, Long>, JpaSpecificationExecutor<MailLog> {
}
