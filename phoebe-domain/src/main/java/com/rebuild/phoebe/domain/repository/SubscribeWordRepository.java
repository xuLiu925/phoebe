package com.rebuild.phoebe.domain.repository;

import com.rebuild.phoebe.domain.entity.SubscribeWord;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

/** SubscribeWord 仓储（Spring Data JPA）。 */
public interface SubscribeWordRepository extends JpaRepository<SubscribeWord, Long>, JpaSpecificationExecutor<SubscribeWord> {
    List<SubscribeWord> findByUnitIdOrderByIdAsc(Long unitId);

    List<SubscribeWord> findByUnitIdIn(Collection<Long> unitIds);

    @Transactional
    @Modifying(flushAutomatically = true)
    @Query("delete from SubscribeWord w where w.unitId = :unitId")
    int deleteByUnitId(@Param("unitId") Long unitId);
}
