package com.rebuild.phoebe.domain.repository;

import com.rebuild.phoebe.domain.entity.MiddlePageVersion;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/** MiddlePageVersion 仓储（Spring Data JPA）。 */
public interface MiddlePageVersionRepository extends JpaRepository<MiddlePageVersion, Long>, JpaSpecificationExecutor<MiddlePageVersion> {
    List<MiddlePageVersion> findByPageIdOrderByVersionNoDesc(Long pageId);
}
