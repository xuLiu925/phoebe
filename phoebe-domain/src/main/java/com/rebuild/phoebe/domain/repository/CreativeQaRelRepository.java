package com.rebuild.phoebe.domain.repository;

import com.rebuild.phoebe.domain.entity.CreativeQaRel;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

/** CreativeQaRel 仓储（Spring Data JPA）。 */
public interface CreativeQaRelRepository extends JpaRepository<CreativeQaRel, Long>, JpaSpecificationExecutor<CreativeQaRel> {
    List<CreativeQaRel> findByCreativeId(Long creativeId);

    /** 批量物理删除（关联表无逻辑删除）；立即执行，保证随后重新插入同一关联不撞唯一键。 */
    @Transactional
    @Modifying(flushAutomatically = true)
    @Query("delete from CreativeQaRel r where r.creativeId = :creativeId")
    int deleteByCreativeId(@Param("creativeId") Long creativeId);
}
