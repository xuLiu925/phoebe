package com.rebuild.phoebe.domain.repository;

import com.rebuild.phoebe.domain.entity.DailyStat;
import com.rebuild.phoebe.domain.enums.Channel;
import com.rebuild.phoebe.domain.enums.Device;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

/** DailyStat 仓储（Spring Data JPA）。 */
public interface DailyStatRepository extends JpaRepository<DailyStat, Long>, JpaSpecificationExecutor<DailyStat> {
    /** 按唯一键累加；返回受影响行数（0 = 该行还不存在）。 */
    @Transactional
    @Modifying(flushAutomatically = true)
    @Query("""
            update DailyStat s
               set s.impressions = s.impressions + :impressions, s.clicks = s.clicks + :clicks, s.cost = s.cost + :cost
             where s.statDate = :date and s.qaId = :qaId and s.device = :device and s.channel = :channel and s.region = :region
            """)
    int increment(@Param("date") LocalDate date, @Param("qaId") Long qaId, @Param("device") Device device,
                  @Param("channel") Channel channel, @Param("region") String region,
                  @Param("impressions") long impressions, @Param("clicks") long clicks, @Param("cost") BigDecimal cost);

    @Query("select coalesce(sum(s.cost), 0) from DailyStat s where s.planId = :planId and s.statDate = :date")
    BigDecimal sumCost(@Param("planId") Long planId, @Param("date") LocalDate date);

    @Query("select coalesce(sum(s.impressions), 0), coalesce(sum(s.clicks), 0) from DailyStat s where s.qaId = :qaId")
    List<Object[]> sumHistory(@Param("qaId") Long qaId);
}
