package com.rebuild.phoebe.domain.repository;

import com.rebuild.phoebe.domain.entity.MpDailyStat;
import com.rebuild.phoebe.domain.enums.Channel;
import com.rebuild.phoebe.domain.enums.Device;
import java.time.LocalDate;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

/** MpDailyStat 仓储（Spring Data JPA）。 */
public interface MpDailyStatRepository extends JpaRepository<MpDailyStat, Long>, JpaSpecificationExecutor<MpDailyStat> {
    @Transactional
    @Modifying(flushAutomatically = true)
    @Query("update MpDailyStat s set s.views = s.views + :views, s.clicks = s.clicks + :clicks "
            + "where s.statDate = :date and s.middlePageId = :pageId and s.device = :device and s.channel = :channel and s.region = :region")
    int increment(@Param("date") LocalDate date, @Param("pageId") Long pageId, @Param("device") Device device,
                  @Param("channel") Channel channel, @Param("region") String region,
                  @Param("views") long views, @Param("clicks") long clicks);
}
