package com.rebuild.phoebe.domain.repository;

import com.rebuild.phoebe.domain.entity.EnterpriseKnowledge;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/** EnterpriseKnowledge 仓储（Spring Data JPA）。 */
public interface EnterpriseKnowledgeRepository extends JpaRepository<EnterpriseKnowledge, Long>, JpaSpecificationExecutor<EnterpriseKnowledge> {
    List<EnterpriseKnowledge> findByAccountIdOrderByIdDesc(Long accountId);
}
