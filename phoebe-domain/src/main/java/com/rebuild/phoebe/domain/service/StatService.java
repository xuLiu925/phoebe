package com.rebuild.phoebe.domain.service;

import com.rebuild.phoebe.domain.entity.DailyStat;
import com.rebuild.phoebe.domain.entity.MpDailyStat;
import com.rebuild.phoebe.domain.entity.QuestionAnswer;
import com.rebuild.phoebe.domain.enums.Channel;
import com.rebuild.phoebe.domain.enums.Device;
import com.rebuild.phoebe.domain.repository.DailyStatRepository;
import com.rebuild.phoebe.domain.repository.MpDailyStatRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** 日报累加与常用聚合。存储结构 [U]，指标 [P:B]。 */
@Service
@RequiredArgsConstructor
public class StatService {
    private final DailyStatRepository statRepository;
    private final MpDailyStatRepository mpStatRepository;

    public static final String UNKNOWN_REGION = "未知";

    public void addQa(QuestionAnswer qa, Device device, LocalDate date, long impressions, long clicks, BigDecimal cost) {
        addQa(qa, device, Channel.ZHIDAO, null, date, impressions, clicks, cost);
    }

    /** 按 日期 × 问答 × 设备 × 渠道 × 地域 累加（渠道、地域用于报表“流量类型 / 分地域” [P:A 截图]）。 */
    public synchronized void addQa(QuestionAnswer qa, Device device, Channel channel, String region, LocalDate date,
                                   long impressions, long clicks, BigDecimal cost) {
        String rg = region == null || region.isBlank() ? UNKNOWN_REGION : region;
        Channel ch = channel == null ? Channel.ZHIDAO : channel;
        if (statRepository.increment(date, qa.getId(), device, ch, rg, impressions, clicks, cost) == 0) {
            DailyStat s = new DailyStat();
            s.setStatDate(date);
            s.setAccountId(qa.getAccountId());
            s.setPlanId(qa.getPlanId());
            s.setUnitId(qa.getUnitId());
            s.setQaId(qa.getId());
            s.setDevice(device);
            s.setChannel(ch);
            s.setRegion(rg);
            s.setImpressions(impressions);
            s.setClicks(clicks);
            s.setCost(cost);
            statRepository.save(s);
        }
    }

    public void addMiddlePage(Long accountId, Long planId, Long pageId, Device device, LocalDate date, long views, long clicks) {
        addMiddlePage(accountId, planId, pageId, device, Channel.ZHIDAO, null, date, views, clicks);
    }

    public synchronized void addMiddlePage(Long accountId, Long planId, Long pageId, Device device, Channel channel, String region,
                                           LocalDate date, long views, long clicks) {
        String rg = region == null || region.isBlank() ? UNKNOWN_REGION : region;
        Channel ch = channel == null ? Channel.ZHIDAO : channel;
        if (mpStatRepository.increment(date, pageId, device, ch, rg, views, clicks) == 0) {
            MpDailyStat s = new MpDailyStat();
            s.setStatDate(date);
            s.setAccountId(accountId);
            s.setPlanId(planId);
            s.setMiddlePageId(pageId);
            s.setDevice(device);
            s.setChannel(ch);
            s.setRegion(rg);
            s.setViews(views);
            s.setClicks(clicks);
            mpStatRepository.save(s);
        }
    }

    public BigDecimal planCost(Long planId, LocalDate date) {
        return toDecimal(statRepository.sumCost(planId, date));
    }

    /** 问答历史展现/点击，用于质量度（点击调权）。 */
    public long[] qaHistory(Long qaId) {
        List<Object[]> rows = statRepository.sumHistory(qaId);
        if (rows.isEmpty() || rows.get(0) == null) {
            return new long[]{0, 0};
        }
        return new long[]{toLong(rows.get(0)[0]), toLong(rows.get(0)[1])};
    }

    public boolean isEmpty() {
        return statRepository.count() == 0;
    }

    public static BigDecimal toDecimal(Object o) {
        if (o == null) {
            return BigDecimal.ZERO;
        }
        return o instanceof BigDecimal b ? b : new BigDecimal(o.toString());
    }

    public static long toLong(Object o) {
        return o == null ? 0 : ((Number) o).longValue();
    }
}
