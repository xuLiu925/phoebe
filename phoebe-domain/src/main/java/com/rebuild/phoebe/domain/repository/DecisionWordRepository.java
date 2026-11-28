package com.rebuild.phoebe.domain.repository;

import com.rebuild.phoebe.domain.entity.DecisionWord;
import com.rebuild.phoebe.domain.enums.DecisionWordType;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/** DecisionWord 仓储（Spring Data JPA）。 */
public interface DecisionWordRepository extends JpaRepository<DecisionWord, Long>, JpaSpecificationExecutor<DecisionWord> {
    List<DecisionWord> findByType(DecisionWordType type);

    List<DecisionWord> findAllByOrderByIdAsc();
}
