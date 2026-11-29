package com.rebuild.phoebe.domain.repository;

import com.rebuild.phoebe.domain.entity.CptPromotion;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** CPT 限时优惠仓储。 */
public interface CptPromotionRepository extends JpaRepository<CptPromotion, Long> {
    List<CptPromotion> findAllByOrderByIdDesc();

    List<CptPromotion> findByPackageCode(String packageCode);
}
