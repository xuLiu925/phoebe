package com.rebuild.phoebe.domain.repository;

import com.rebuild.phoebe.domain.entity.CptAskOrder;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** CPT 询价单仓储。 */
public interface CptAskOrderRepository extends JpaRepository<CptAskOrder, Long> {
    List<CptAskOrder> findByAccountIdOrderByIdDesc(Long accountId);

    List<CptAskOrder> findAllByOrderByIdDesc();
}
