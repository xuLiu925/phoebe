package com.rebuild.phoebe.domain.repository;

import com.rebuild.phoebe.domain.entity.Plan;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/** Plan 仓储（Spring Data JPA）。 */
public interface PlanRepository extends JpaRepository<Plan, Long>, JpaSpecificationExecutor<Plan> {
    List<Plan> findByAccountIdOrderByIdDesc(Long accountId);

    long countByAccountId(Long accountId);

    long countByAccountIdAndPlanType(Long accountId, com.rebuild.phoebe.domain.enums.PlanType planType);

    List<Plan> findByCptOrderId(Long cptOrderId);

    List<Plan> findByCptOrderIdIn(java.util.Collection<Long> cptOrderIds);

    long countByAccountIdAndName(Long accountId, String name);

    long countByAccountIdAndNameAndIdNot(Long accountId, String name, Long id);

    /** 只更新前链字段，不走乐观锁（异步刷新不能和用户编辑互相覆盖）。 */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Plan p set p.frontStatus = :status, p.frontReasons = :reasons, p.frontRefreshTime = :time where p.id = :id")
    int updateFrontChain(@Param("id") Long id, @Param("status") String status, @Param("reasons") String reasons,
                         @Param("time") LocalDateTime time);
}
