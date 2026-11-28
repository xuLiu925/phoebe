package com.rebuild.phoebe.domain.repository;

import com.rebuild.phoebe.domain.entity.ImageAsset;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/** ImageAsset 仓储（Spring Data JPA）。 */
public interface ImageAssetRepository extends JpaRepository<ImageAsset, Long>, JpaSpecificationExecutor<ImageAsset> {
    List<ImageAsset> findByAccountIdOrderByIdDesc(Long accountId);
}
