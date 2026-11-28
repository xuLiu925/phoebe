package com.rebuild.phoebe.web;

import com.rebuild.phoebe.domain.entity.CptOrder;
import com.rebuild.phoebe.domain.entity.HuabiaoOccupation;
import com.rebuild.phoebe.domain.enums.WhiteListType;
import com.rebuild.phoebe.domain.repository.HuabiaoOccupationRepository;
import com.rebuild.phoebe.domain.service.cpt.CptQuestionToolService;
import com.rebuild.phoebe.domain.service.whitelist.WhiteListService;
import com.rebuild.phoebe.domain.validate.dto.CptDateRange;
import com.rebuild.phoebe.simulator.cpt.CptService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * CPT 下单校验链：词长度（GBK 字节 + 短词白名单）→ 华表账户黑名单 / 关键词黑名单 / 品专华表冲突 → CPT 订单冲突。
 * 演示数据：“面霜”第 3~9 天已被品专华表买断；“祛斑霜”精确黑名单；“医美”“三甲”模糊黑名单；“SK”短词白名单。
 */
@SpringBootTest
@Transactional
class CptHuabiaoTest extends TestSupport {
    @Autowired CptService cpt;
    @Autowired WhiteListService whiteListService;
    @Autowired HuabiaoOccupationRepository occupationRepository;
    @Autowired CptQuestionToolService toolService;

    private final LocalDate today = LocalDate.now();

    @Test
    void dateRangeCalculation() {
        List<CptDateRange> occupied = List.of(new CptDateRange(today.plusDays(2), today.plusDays(3)),
                new CptDateRange(today.plusDays(6), today.plusDays(20)));
        List<CptDateRange> free = CptDateRange.calculateAvailableRanges(today, today.plusDays(9), occupied);
        assertThat(free).extracting(CptDateRange::toDateRangeString)
                .containsExactly(today + "~" + today.plusDays(1), today.plusDays(4) + "~" + today.plusDays(5));
        assertThat(CptDateRange.isRangeOverlapAll(List.of(new CptDateRange(today.plusDays(6), today.plusDays(8))), occupied)).isTrue();
    }

    @Test
    void accountAndKeywordBlacklists() {
        asAdvertiser(1);
        assertThatThrownBy(() -> cpt.create(1L, "祛斑霜", today, today)).hasMessageContaining("华表关键词黑名单");
        assertThatThrownBy(() -> cpt.create(1L, "医美眼霜", today, today)).hasMessageContaining("（医美）");
        whiteListService.add(WhiteListType.HUABIAO_USER_ID_BLACKLIST, "1", "测试");
        assertThatThrownBy(() -> cpt.create(1L, "眼霜", today, today)).hasMessageContaining("华表黑名单");
    }

    @Test
    void shortKeywordNeedsWhitelist() {
        asAdvertiser(1);
        assertThatThrownBy(() -> cpt.create(1L, "ab", today, today)).hasMessageContaining("至少 4 个字节");
        assertThat(cpt.create(1L, "SK", today, today).getKeyword()).isEqualTo("SK");
    }

    @Test
    void huabiaoPartialConflictCanBeIgnored() {
        asAdvertiser(1);
        // 面霜：第 1~5 天，其中第 3~5 天与品专华表冲突
        assertThatThrownBy(() -> cpt.create(1L, "面霜", today.plusDays(1), today.plusDays(5)))
                .hasMessageContaining("部分时段冲突").hasMessageContaining(today.plusDays(3) + "~" + today.plusDays(5));
        // 全部落在冲突区间：不能买
        assertThatThrownBy(() -> cpt.create(1L, "面霜", today.plusDays(4), today.plusDays(6)))
                .hasMessageContaining("品专华表买断");
        CptService.Quote q = cpt.quote("面霜", today.plusDays(1), today.plusDays(5));
        assertThat(q.isPartial()).isTrue();
        assertThat(q.getAvailableDays()).isEqualTo(2);
        // 忽略冲突：只买第 1~2 天，按 2 天扣款
        List<CptOrder> orders = cpt.create(1L, "面霜", today.plusDays(1), today.plusDays(5), true);
        assertThat(orders).hasSize(1);
        assertThat(orders.get(0).getStartDate()).isEqualTo(today.plusDays(1));
        assertThat(orders.get(0).getEndDate()).isEqualTo(today.plusDays(2));
        assertThat(orders.get(0).getTotalPrice()).isEqualByComparingTo(orders.get(0).getDailyPrice().multiply(java.math.BigDecimal.valueOf(2)));
    }

    @Test
    void cptPartialConflictSplitsIntoAvailableOrders() {
        asAdvertiser(2);
        cpt.create(6L, "眼霜", today.plusDays(2), today.plusDays(3));
        asAdvertiser(1);
        assertThatThrownBy(() -> cpt.create(1L, "眼霜", today.plusDays(1), today.plusDays(5)))
                .hasMessageContaining("部分日期该词已被包断");
        List<CptOrder> orders = cpt.create(1L, "眼霜", today.plusDays(1), today.plusDays(5), true);
        assertThat(orders).extracting(o -> o.getStartDate() + "~" + o.getEndDate())
                .containsExactly(today.plusDays(1) + "~" + today.plusDays(1), today.plusDays(4) + "~" + today.plusDays(5));
    }

    @Test
    void salesQuestionTool() {
        asAdvertiser(1);
        HuabiaoOccupation o = new HuabiaoOccupation();
        o.setWord("眼霜");
        o.setStartDate(today.plusDays(8));
        o.setEndDate(today.plusDays(9));
        o.setSource("品专");
        occupationRepository.save(o);
        asAdvertiser(2);
        cpt.create(6L, "眼霜", today, today.plusDays(1));
        asAdvertiser(1);
        Map<String, CptQuestionToolService.CptQuestionCoverRangeVo> r = toolService
                .queryCptQuestionCoverRanges(1L, "眼霜\n醫美护肤，ab\n面霜", today, today.plusDays(9))
                .stream().collect(Collectors.toMap(CptQuestionToolService.CptQuestionCoverRangeVo::getQuestionText, Function.identity()));
        assertThat(r).containsKeys("眼霜", "医美护肤", "ab", "面霜"); // 繁体自动转简体
        assertThat(r.get("眼霜").getIsConflict()).isTrue();
        assertThat(r.get("眼霜").getIsConflictWithHuabiao()).isTrue();
        assertThat(r.get("眼霜").getTimeRange()).isEqualTo(today.plusDays(2) + "~" + today.plusDays(7));
        assertThat(r.get("医美护肤").getIsHitQueryBlackList()).isTrue();
        assertThat(r.get("医美护肤").getBlackKeywords()).containsExactly("医美");
        assertThat(r.get("医美护肤").getTimeRange()).isEmpty();
        assertThat(r.get("ab").getIsNotShortKeywordsWhite()).isTrue();
        assertThat(r.get("面霜").getHuabiaoConflictIntervals()).containsExactly(today.plusDays(3) + "~" + today.plusDays(9));
        assertThat(r.get("面霜").getTimeRange()).isEqualTo(today + "~" + today.plusDays(2));
    }
}
