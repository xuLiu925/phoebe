package com.rebuild.phoebe.domain.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Tuple;
import jakarta.persistence.TupleElement;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Selection;
import com.rebuild.phoebe.domain.enums.Channel;
import com.rebuild.phoebe.common.BizException;
import com.rebuild.phoebe.domain.entity.DailyStat;
import com.rebuild.phoebe.domain.entity.MiddlePage;
import com.rebuild.phoebe.domain.entity.MpDailyStat;
import com.rebuild.phoebe.domain.entity.Plan;
import com.rebuild.phoebe.domain.entity.QuestionAnswer;
import com.rebuild.phoebe.domain.entity.Unit;
import com.rebuild.phoebe.domain.enums.Device;
import com.rebuild.phoebe.domain.repository.DailyStatRepository;
import com.rebuild.phoebe.domain.repository.MiddlePageRepository;
import com.rebuild.phoebe.domain.repository.MpDailyStatRepository;
import com.rebuild.phoebe.domain.repository.PlanRepository;
import com.rebuild.phoebe.domain.repository.QuestionAnswerRepository;
import com.rebuild.phoebe.domain.repository.UnitRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 数据报告 [P:A,B]：
 * 问答维度：展现、点击、点击率、消费、平均点击价格；中间页（不区分模块）：展现、点击、点击率。
 * 默认最近一周（截止昨日）；可按时间、报告类型、推广设备筛选。
 */
@Service
@RequiredArgsConstructor
public class ReportService {
    public enum Level { ACCOUNT, PLAN, UNIT, QA, MIDDLE_PAGE }

    private final DailyStatRepository statRepository;
    private final MpDailyStatRepository mpStatRepository;
    private final PlanRepository planRepository;
    private final UnitRepository unitRepository;
    private final QuestionAnswerRepository qaRepository;
    private final MiddlePageRepository middlePageRepository;
    private final EntityManager entityManager;

    /** 流量类型 [P:A 截图]：全部 / 知道 / 宝宝知道（不含app）/ 宝宝知道app。网页搜索流量计入“知道” [I]。 */
    public enum Flow { ALL, ZHIDAO, BAOBAO, BAOBAO_APP }

    private static List<String> channels(Flow flow) {
        if (flow == null) {
            return null;
        }
        return switch (flow) {
            case ZHIDAO -> List.of("SEARCH", "ZHIDAO");
            case BAOBAO -> List.of("BAOBAO");
            case BAOBAO_APP -> List.of("BAOBAO_APP");
            default -> null;
        };
    }

    public Map<String, Object> report(Long accountId, Level level, LocalDate from, LocalDate to, Device device, Long planId, Long unitId) {
        return report(accountId, level, from, to, device, planId, unitId, Flow.ALL, false);
    }

    /**
     * @param flow     流量类型筛选
     * @param byRegion true = 分地域（每个对象按网民地域拆成多行）[P:A 截图“地域类型：全地域/分地域”]
     */
    public Map<String, Object> report(Long accountId, Level level, LocalDate from, LocalDate to, Device device, Long planId, Long unitId,
                                      Flow flow, boolean byRegion) {
        List<String> ch = channels(flow);
        LocalDate f = from == null ? LocalDate.now().minusDays(7) : from;
        LocalDate t = to == null ? LocalDate.now().minusDays(1) : to;
        if (f.isAfter(t)) {
            throw BizException.badRequest("开始日期不能晚于结束日期");
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("level", level);
        result.put("from", f);
        result.put("to", t);
        if (level == Level.MIDDLE_PAGE) {
            result.put("rows", middlePageRows(accountId, f, t, device, planId, ch, byRegion));
            result.put("trend", mpTrend(accountId, f, t, device, planId, ch));
            return result;
        }
        String groupAttr = switch (level) {
            case PLAN -> "planId";
            case UNIT -> "unitId";
            case QA -> "qaId";
            default -> "accountId";
        };
        StatFilter filter = new StatFilter(accountId, f, t, device, planId, unitId, ch);
        List<Map<String, Object>> raw = aggregate(DailyStat.class, filter,
                byRegion ? List.of(groupAttr, "region") : List.of(groupAttr), List.of("target_id", "region"),
                DAILY_SUMS, false);
        Set<Long> ids = raw.stream().map(r -> StatService.toLong(r.get("target_id"))).collect(Collectors.toSet());
        Map<Long, String> names = names(level, ids);
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Map<String, Object> r : raw) {
            long id = StatService.toLong(r.get("target_id"));
            Map<String, Object> m = metrics(id, names.getOrDefault(id, "(已删除 #" + id + ")"),
                    StatService.toLong(r.get("impressions")), StatService.toLong(r.get("clicks")), StatService.toDecimal(r.get("cost")));
            if (byRegion) {
                m.put("region", String.valueOf(r.get("region")));
            }
            rows.add(m);
        }
        rows.sort((a, b) -> ((BigDecimal) b.get("cost")).compareTo((BigDecimal) a.get("cost")));
        result.put("rows", rows);

        List<Map<String, Object>> trendRaw = aggregate(DailyStat.class, filter, List.of("statDate"), List.of("stat_date"),
                DAILY_SUMS, true);
        Map<String, Map<String, Object>> byDate = new LinkedHashMap<>();
        for (Map<String, Object> r : trendRaw) {
            byDate.put(String.valueOf(r.get("stat_date")), r);
        }
        List<Map<String, Object>> trend = new ArrayList<>();
        long ti = 0, tc = 0;
        BigDecimal tcost = BigDecimal.ZERO;
        for (LocalDate d = f; !d.isAfter(t); d = d.plusDays(1)) {
            Map<String, Object> r = byDate.get(d.toString());
            long imp = r == null ? 0 : StatService.toLong(r.get("impressions"));
            long clk = r == null ? 0 : StatService.toLong(r.get("clicks"));
            BigDecimal cost = r == null ? BigDecimal.ZERO : StatService.toDecimal(r.get("cost"));
            ti += imp;
            tc += clk;
            tcost = tcost.add(cost);
            Map<String, Object> m = metrics(null, d.toString(), imp, clk, cost);
            trend.add(m);
        }
        result.put("trend", trend);
        result.put("summary", metrics(null, "合计", ti, tc, tcost));
        return result;
    }

    /** 日报聚合指标：结果别名 → 实体属性（SUM）。 */
    private static final Map<String, String> DAILY_SUMS = orderedMap("impressions", "impressions", "clicks", "clicks", "cost", "cost");
    private static final Map<String, String> MP_SUMS = orderedMap("impressions", "views", "clicks", "clicks");

    private static Map<String, String> orderedMap(String... kv) {
        Map<String, String> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            m.put(kv[i], kv[i + 1]);
        }
        return m;
    }

    /** 报表公共筛选条件；unitId 只对问答日报生效。 */
    private record StatFilter(Long accountId, LocalDate from, LocalDate to, Device device, Long planId, Long unitId,
                              List<String> channels) {
    }

    /**
     * 按 groupAttrs 分组求和（JPA Criteria，等价于 SELECT g..., SUM(x)... WHERE ... GROUP BY g...）。
     *
     * @param groupAliases 与 groupAttrs 一一对应的结果别名
     * @param sums         结果别名 → 求和的实体属性
     * @param orderByGroup true = 按第一个分组字段升序
     */
    private List<Map<String, Object>> aggregate(Class<?> entity, StatFilter filter, List<String> groupAttrs,
                                                List<String> groupAliases, Map<String, String> sums, boolean orderByGroup) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<Tuple> q = cb.createTupleQuery();
        Root<?> root = q.from(entity);
        List<Selection<?>> selections = new ArrayList<>();
        List<Expression<?>> groups = new ArrayList<>();
        for (int i = 0; i < groupAttrs.size(); i++) {
            Path<Object> g = root.get(groupAttrs.get(i));
            groups.add(g);
            selections.add(g.alias(groupAliases.get(i)));
        }
        sums.forEach((alias, attr) -> selections.add(cb.sum(root.<Number>get(attr)).alias(alias)));
        List<Predicate> ps = new ArrayList<>();
        if (filter.channels() != null) {
            ps.add(root.get("channel").in(filter.channels().stream().map(Channel::valueOf).collect(Collectors.toList())));
        }
        ps.add(cb.equal(root.get("accountId"), filter.accountId()));
        ps.add(cb.greaterThanOrEqualTo(root.get("statDate"), filter.from()));
        ps.add(cb.lessThanOrEqualTo(root.get("statDate"), filter.to()));
        if (filter.device() != null) {
            ps.add(cb.equal(root.get("device"), filter.device()));
        }
        if (filter.planId() != null) {
            ps.add(cb.equal(root.get("planId"), filter.planId()));
        }
        if (filter.unitId() != null) {
            ps.add(cb.equal(root.get("unitId"), filter.unitId()));
        }
        q.multiselect(selections).where(ps.toArray(new Predicate[0])).groupBy(groups);
        if (orderByGroup) {
            q.orderBy(cb.asc(groups.get(0)));
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Tuple tuple : entityManager.createQuery(q).getResultList()) {
            Map<String, Object> row = new LinkedHashMap<>();
            for (TupleElement<?> e : tuple.getElements()) {
                row.put(e.getAlias(), tuple.get(e));
            }
            rows.add(row);
        }
        return rows;
    }

    private List<Map<String, Object>> middlePageRows(Long accountId, LocalDate f, LocalDate t, Device device, Long planId,
                                                     List<String> ch, boolean byRegion) {
        StatFilter filter = new StatFilter(accountId, f, t, device, planId, null, ch);
        List<Map<String, Object>> raw = aggregate(MpDailyStat.class, filter,
                byRegion ? List.of("middlePageId", "region") : List.of("middlePageId"), List.of("target_id", "region"),
                MP_SUMS, false);
        Set<Long> ids = raw.stream().map(r -> StatService.toLong(r.get("target_id"))).collect(Collectors.toSet());
        Map<Long, String> names = names(Level.MIDDLE_PAGE, ids);
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Map<String, Object> r : raw) {
            long id = StatService.toLong(r.get("target_id"));
            Map<String, Object> m = metrics(id, names.getOrDefault(id, "(已删除 #" + id + ")"),
                    StatService.toLong(r.get("impressions")), StatService.toLong(r.get("clicks")), null);
            if (byRegion) {
                m.put("region", String.valueOf(r.get("region")));
            }
            rows.add(m);
        }
        return rows;
    }

    private List<Map<String, Object>> mpTrend(Long accountId, LocalDate f, LocalDate t, Device device, Long planId, List<String> ch) {
        List<Map<String, Object>> raw = aggregate(MpDailyStat.class, new StatFilter(accountId, f, t, device, planId, null, ch),
                List.of("statDate"), List.of("stat_date"), MP_SUMS, true);
        Map<String, Map<String, Object>> byDate = raw.stream().collect(Collectors.toMap(r -> String.valueOf(r.get("stat_date")), Function.identity()));
        List<Map<String, Object>> trend = new ArrayList<>();
        for (LocalDate d = f; !d.isAfter(t); d = d.plusDays(1)) {
            Map<String, Object> r = byDate.get(d.toString());
            trend.add(metrics(null, d.toString(), r == null ? 0 : StatService.toLong(r.get("impressions")),
                    r == null ? 0 : StatService.toLong(r.get("clicks")), null));
        }
        return trend;
    }

    private Map<String, Object> metrics(Long id, String name, long imp, long clk, BigDecimal cost) {
        Map<String, Object> m = new LinkedHashMap<>();
        if (id != null) {
            m.put("targetId", id);
        }
        m.put("name", name);
        m.put("impressions", imp);
        m.put("clicks", clk);
        m.put("ctr", imp == 0 ? BigDecimal.ZERO : BigDecimal.valueOf(clk * 100.0 / imp).setScale(2, RoundingMode.HALF_UP));
        if (cost != null) {
            m.put("cost", cost.setScale(2, RoundingMode.HALF_UP));
            m.put("cpc", clk == 0 ? BigDecimal.ZERO : cost.divide(BigDecimal.valueOf(clk), 2, RoundingMode.HALF_UP));
        }
        return m;
    }

    private Map<Long, String> names(Level level, Set<Long> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        return switch (level) {
            case PLAN -> planRepository.findAllById(ids).stream().collect(Collectors.toMap(Plan::getId, Plan::getName));
            case UNIT -> unitRepository.findAllById(ids).stream().collect(Collectors.toMap(Unit::getId, Unit::getName));
            case QA -> qaRepository.findAllById(ids).stream().collect(Collectors.toMap(QuestionAnswer::getId, QuestionAnswer::getQuestion));
            case MIDDLE_PAGE -> middlePageRepository.findAllById(ids).stream().collect(Collectors.toMap(MiddlePage::getId, MiddlePage::getName));
            default -> ids.stream().collect(Collectors.toMap(i -> i, i -> "账户合计"));
        };
    }
}
