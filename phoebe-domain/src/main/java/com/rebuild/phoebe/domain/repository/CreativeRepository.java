package com.rebuild.phoebe.domain.repository;

import com.rebuild.phoebe.domain.entity.Creative;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/** Creative 仓储（Spring Data JPA）。 */
public interface CreativeRepository extends JpaRepository<Creative, Long>, JpaSpecificationExecutor<Creative> {
    List<Creative> findByUnitIdOrderByIdDesc(Long unitId);

    List<Creative> findByUnitId(Long unitId);

    List<Creative> findByPlanId(Long planId);

    long countByUnitId(Long unitId);
}
