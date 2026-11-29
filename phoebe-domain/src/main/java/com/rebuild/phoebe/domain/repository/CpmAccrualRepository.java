package com.rebuild.phoebe.domain.repository;

import com.rebuild.phoebe.domain.entity.CpmAccrual;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/** CPM 计费累计仓储。 */
public interface CpmAccrualRepository extends JpaRepository<CpmAccrual, Long> {
    Optional<CpmAccrual> findByQaId(Long qaId);

    List<CpmAccrual> findByAccountIdOrderByIdDesc(Long accountId);
}
