package com.rebuild.phoebe.domain.repository;

import com.rebuild.phoebe.domain.entity.CptSalesOrder;
import com.rebuild.phoebe.domain.enums.CptOrderStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

/** CPT 订单仓储。 */
public interface CptSalesOrderRepository extends JpaRepository<CptSalesOrder, Long> {
    List<CptSalesOrder> findByAccountIdOrderByIdDesc(Long accountId);

    List<CptSalesOrder> findAllByOrderByIdDesc();

    List<CptSalesOrder> findByAskOrderId(Long askOrderId);

    List<CptSalesOrder> findByAskOrderIdAndStatusIn(Long askOrderId, Collection<CptOrderStatus> statuses);

    List<CptSalesOrder> findByStatusIn(Collection<CptOrderStatus> statuses);
}
