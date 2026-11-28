package com.rebuild.phoebe.domain.repository;

import com.rebuild.phoebe.domain.entity.HuabiaoOccupation;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/** HuabiaoOccupation 仓储（Spring Data JPA）。 */
public interface HuabiaoOccupationRepository extends JpaRepository<HuabiaoOccupation, Long>, JpaSpecificationExecutor<HuabiaoOccupation> {
    /** 与 [start, end] 有交集的已售排期：startDate &lt;= end 且 endDate &gt;= start。 */
    List<HuabiaoOccupation> findByWordInAndStartDateLessThanEqualAndEndDateGreaterThanEqual(
            Collection<String> words, LocalDate end, LocalDate start);

    List<HuabiaoOccupation> findAllByOrderByStartDateAsc();
}
