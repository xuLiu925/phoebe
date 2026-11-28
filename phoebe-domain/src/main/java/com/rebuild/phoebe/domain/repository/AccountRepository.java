package com.rebuild.phoebe.domain.repository;

import com.rebuild.phoebe.domain.entity.Account;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

/** Account 仓储（Spring Data JPA）。 */
public interface AccountRepository extends JpaRepository<Account, Long>, JpaSpecificationExecutor<Account> {
    List<Account> findAllByOrderByIdAsc();

    /** 余额原子增减（delta 可为负）。不走乐观锁：余额是计数器，由并发扣费共同修改。 */
    @Transactional
    @Modifying(flushAutomatically = true)
    @Query("update Account a set a.balance = a.balance + :delta where a.id = :id")
    int addBalance(@Param("id") Long id, @Param("delta") BigDecimal delta);
}
