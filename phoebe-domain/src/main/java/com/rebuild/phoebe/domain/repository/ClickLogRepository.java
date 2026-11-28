package com.rebuild.phoebe.domain.repository;

import com.rebuild.phoebe.domain.entity.ClickLog;
import java.time.LocalDateTime;
import java.util.Collection;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/** ClickLog 仓储（Spring Data JPA）。 */
public interface ClickLogRepository extends JpaRepository<ClickLog, Long>, JpaSpecificationExecutor<ClickLog> {
    long countByImpressionIdInAndClickTypeAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(
            Collection<Long> impressionIds, String clickType, LocalDateTime from, LocalDateTime to);
}
