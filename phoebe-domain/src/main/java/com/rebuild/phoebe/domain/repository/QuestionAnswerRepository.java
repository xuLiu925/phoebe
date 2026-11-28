package com.rebuild.phoebe.domain.repository;

import com.rebuild.phoebe.domain.entity.QuestionAnswer;
import com.rebuild.phoebe.domain.enums.AuditStatus;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

/** QuestionAnswer 仓储（Spring Data JPA）。 */
public interface QuestionAnswerRepository extends JpaRepository<QuestionAnswer, Long>, JpaSpecificationExecutor<QuestionAnswer> {
    long countByUnitId(Long unitId);

    long countByUnitIdAndAuditStatus(Long unitId, AuditStatus auditStatus);

    long countByPlanId(Long planId);

    List<QuestionAnswer> findByUnitId(Long unitId);

    List<QuestionAnswer> findByPlanId(Long planId);

    List<QuestionAnswer> findByAccountId(Long accountId);

    List<QuestionAnswer> findByAuditStatus(AuditStatus auditStatus);

    /** 创建时间开区间 (from, to)。 */
    List<QuestionAnswer> findByCreatedAtAfterAndCreatedAtBefore(LocalDateTime from, LocalDateTime to);

    /** 只写回附加信息（质量分等），不改版本号，避免与用户编辑产生乐观锁冲突。 */
    @Transactional
    @Modifying(flushAutomatically = true)
    @Query("update QuestionAnswer q set q.attachInfo = :attachInfo, q.updatedAt = :now where q.id = :id")
    int updateAttachInfo(@Param("id") Long id, @Param("attachInfo") String attachInfo, @Param("now") LocalDateTime now);
}
