package com.rebuild.phoebe.domain.repository;

import com.rebuild.phoebe.domain.entity.WhiteListItem;
import com.rebuild.phoebe.domain.enums.WhiteListType;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/** WhiteListItem 仓储（Spring Data JPA）。 */
public interface WhiteListItemRepository extends JpaRepository<WhiteListItem, Long>, JpaSpecificationExecutor<WhiteListItem> {
    boolean existsByTypeAndItemValue(WhiteListType type, String itemValue);

    List<WhiteListItem> findByTypeOrderByIdAsc(WhiteListType type);

    List<WhiteListItem> findAllByOrderByIdAsc();
}
