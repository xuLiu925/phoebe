package com.rebuild.phoebe.domain.repository;

import com.rebuild.phoebe.domain.entity.QuestionLibrary;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/** QuestionLibrary 仓储（Spring Data JPA）。 */
public interface QuestionLibraryRepository extends JpaRepository<QuestionLibrary, Long>, JpaSpecificationExecutor<QuestionLibrary> {
    List<QuestionLibrary> findAllByOrderByPvDesc();
}
