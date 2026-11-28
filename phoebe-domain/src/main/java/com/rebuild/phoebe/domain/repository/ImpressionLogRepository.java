package com.rebuild.phoebe.domain.repository;

import com.rebuild.phoebe.domain.entity.ImpressionLog;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** ImpressionLog 仓储（Spring Data JPA）。 */
public interface ImpressionLogRepository extends JpaRepository<ImpressionLog, Long>, JpaSpecificationExecutor<ImpressionLog> {
    long countByCptOrderId(Long cptOrderId);

    long countByCptOrderIdAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(Long cptOrderId, LocalDateTime from, LocalDateTime to);

    @Query("select i.id from ImpressionLog i where i.cptOrderId = :cptOrderId")
    List<Long> findIdsByCptOrderId(@Param("cptOrderId") Long cptOrderId);
}
