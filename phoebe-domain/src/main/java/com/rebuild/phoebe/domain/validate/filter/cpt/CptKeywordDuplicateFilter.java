package com.rebuild.phoebe.domain.validate.filter.cpt;

import com.rebuild.phoebe.domain.common.utils.JsonUtils;
import com.rebuild.phoebe.domain.entity.CptOrder;
import com.rebuild.phoebe.domain.repository.CptOrderRepository;
import com.rebuild.phoebe.domain.validate.base.AbstractCheckFilter;
import com.rebuild.phoebe.domain.validate.base.ErrorCode;
import com.rebuild.phoebe.domain.validate.dto.BizError;
import com.rebuild.phoebe.domain.validate.dto.CheckResult;
import com.rebuild.phoebe.domain.validate.dto.CptBizObject;
import com.rebuild.phoebe.domain.validate.dto.CptDateRange;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * CPT 词与其他订单的时段冲突检查（同一个词同一天只卖给一家 [C]）。
 * <ul>
 *   <li>开始日期早于今天的部分不再检查（已过去的日期）；全部已过去则不允许再提交</li>
 *   <li>全部时段都被占用：拒绝</li>
 *   <li>部分时段被占用：提示冲突时段；客户选择忽略后，只购买可用时段</li>
 * </ul>
 */
@Slf4j
@Service
public class CptKeywordDuplicateFilter extends AbstractCheckFilter<CptBizObject> {
    @Autowired
    private CptOrderRepository cptOrderRepository;

    @Override
    public CheckResult<CptBizObject> check(Long userId, Long opUid, CptBizObject model) {
        CheckResult<CptBizObject> checkResult = CheckResult.of(model);

        // 统一处理时段，除去已经过去的日期
        List<CptDateRange> lockRanges = removePastRanges(model.getAvailableRanges());
        if (lockRanges.isEmpty()) {
            checkResult.setError(new BizError(ErrorCode.CPT_IDEA_CANNOT_UPDATE_AFTER_COMPLETED));
            return checkResult;
        }

        List<CptDateRange> otherRanges = getOccupiedRanges(model.getKeywordNorm(), model.getExcludeQaId()).stream()
                .filter(r -> !Objects.equals(r.getOwnerId(), model.getExcludeOrderId()))
                .collect(Collectors.toList());
        boolean passed = lockRanges.stream().noneMatch(r -> CptDateRange.isRangeOverlap(r, otherRanges));
        log.info("keyword: {}, lockRanges: {}, otherRanges: {}, passed: {}", model.getKeywordNorm(),
                JsonUtils.toJson(lockRanges), JsonUtils.toJson(otherRanges), passed);
        if (passed) {
            model.setAvailableRanges(lockRanges);
            return checkResult;
        }
        if (CptDateRange.isRangeOverlapAll(lockRanges, otherRanges)) {
            checkResult.setError(new BizError(ErrorCode.CPT_IDEA_TITLE_DUPLICATE));
            return checkResult;
        }
        String conflictPeriods = CptDateRange.join(CptDateRange.intersect(lockRanges, otherRanges));
        if (!model.isIgnoreConflict()) {
            checkResult.setError(BizError.getBizError(ErrorCode.CPT_IDEA_TITLE_DUPLICATE_PARTIAL,
                    ErrorCode.CPT_IDEA_TITLE_DUPLICATE_PARTIAL.getMsg() + "，冲突时段：" + conflictPeriods));
            return checkResult;
        }
        // 忽略部分冲突并提交，修改可售时段
        List<CptDateRange> periods = CptDateRange.subtract(lockRanges, otherRanges);
        log.info("keyword: {}, availablePeriods after removing conflict periods: {}", model.getKeywordNorm(),
                CptDateRange.join(periods));
        model.getIgnoredConflicts().add("CPT 冲突 " + conflictPeriods);
        model.setAvailableRanges(periods);
        return checkResult;
    }

    /** 该词所有有效订单占用的时段（已取消的订单立即释放排期）。 */
    public List<CptDateRange> getOccupiedRanges(String keywordNorm) {
        return getOccupiedRanges(keywordNorm, null);
    }

    /** 同上，排除某个问题自己的排期（修改 CPT 问题时用）。 */
    public List<CptDateRange> getOccupiedRanges(String keywordNorm, Long excludeQaId) {
        LocalDate today = LocalDate.now();
        return cptOrderRepository.findByKeywordNormAndStatusAndEndDateGreaterThanEqual(keywordNorm, CptOrder.ACTIVE, today)
                .stream()
                .filter(o -> excludeQaId == null || !Objects.equals(o.getQaId(), excludeQaId))
                .map(o -> new CptDateRange(o.getId(), o.getStartDate(), o.getEndDate()))
                .collect(Collectors.toList());
    }

    private List<CptDateRange> removePastRanges(List<CptDateRange> ranges) {
        LocalDate today = LocalDate.now();
        return ranges.stream()
                .filter(r -> !r.getEnd().isBefore(today))
                .map(r -> new CptDateRange(r.getOwnerId(), r.getStart().isBefore(today) ? today : r.getStart(), r.getEnd()))
                .collect(Collectors.toList());
    }
}
