package com.rebuild.phoebe.domain.repository;

import com.rebuild.phoebe.domain.entity.EventTrack;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/** EventTrack 仓储（Spring Data JPA）。 */
public interface EventTrackRepository extends JpaRepository<EventTrack, Long>, JpaSpecificationExecutor<EventTrack> {
    List<EventTrack> findTop100ByOrderByIdDesc();

    List<EventTrack> findByEventTypeAndEventStageOrderByIdDesc(String eventType, String eventStage);
}
