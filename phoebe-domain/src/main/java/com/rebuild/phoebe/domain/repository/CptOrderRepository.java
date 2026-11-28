package com.rebuild.phoebe.domain.repository;

import com.rebuild.phoebe.domain.entity.CptOrder;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/** CptOrder 仓储（Spring Data JPA）。 */
public interface CptOrderRepository extends JpaRepository<CptOrder, Long>, JpaSpecificationExecutor<CptOrder> {
    List<CptOrder> findByAccountIdOrderByIdDesc(Long accountId);

    List<CptOrder> findByQaIdAndStatus(Long qaId, String status);

    List<CptOrder> findBySalesOrderIdOrderByIdDesc(Long salesOrderId);

    List<CptOrder> findBySalesOrderIdAndStatus(Long salesOrderId, String status);

    List<CptOrder> findBySalesOrderIdIn(java.util.Collection<Long> salesOrderIds);

    List<CptOrder> findByStatusAndEndDateGreaterThanEqual(String status, LocalDate date);

    List<CptOrder> findByKeywordNormAndStatusAndEndDateGreaterThanEqual(String keywordNorm, String status, LocalDate date);

    /** 有效且日期覆盖 date 的订单。 */
    List<CptOrder> findByStatusAndStartDateLessThanEqualAndEndDateGreaterThanEqual(String status, LocalDate start, LocalDate end);

    /** 与 [start, end] 有交集的同词订单：startDate &lt;= end 且 endDate &gt;= start。 */
    List<CptOrder> findByKeywordNormAndStatusAndStartDateLessThanEqualAndEndDateGreaterThanEqual(
            String keywordNorm, String status, LocalDate end, LocalDate start);
}
