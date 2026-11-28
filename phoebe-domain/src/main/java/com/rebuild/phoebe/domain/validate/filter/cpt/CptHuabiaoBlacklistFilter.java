package com.rebuild.phoebe.domain.validate.filter.cpt;

import com.google.common.collect.Lists;
import com.rebuild.phoebe.domain.api.resource.ResourceFacade;
import com.rebuild.phoebe.domain.api.resource.WordConflictDto;
import com.rebuild.phoebe.domain.common.utils.JsonUtils;
import com.rebuild.phoebe.domain.enums.DecisionWordType;
import com.rebuild.phoebe.domain.enums.HitBlackListMode;
import com.rebuild.phoebe.domain.enums.WhiteListType;
import com.rebuild.phoebe.domain.service.question.QuestionCheckService;
import com.rebuild.phoebe.domain.service.whitelist.WhiteListService;
import com.rebuild.phoebe.domain.validate.base.AbstractCheckFilter;
import com.rebuild.phoebe.domain.validate.base.ErrorCode;
import com.rebuild.phoebe.domain.validate.dto.BizError;
import com.rebuild.phoebe.domain.validate.dto.CheckResult;
import com.rebuild.phoebe.domain.validate.dto.CptBizObject;
import com.rebuild.phoebe.domain.validate.dto.CptDateRange;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * CPT 华表相关校验，顺序与原项目一致：
 * <ol>
 *   <li>账户是否在华表账户黑名单</li>
 *   <li>词是否命中华表关键词黑名单（精确）</li>
 *   <li>词是否命中华表关键词黑名单（模糊，提示命中的黑名单词）</li>
 *   <li>是否与品专在华表的买词冲突：整段冲突拒绝；部分冲突提示冲突时段，客户可选择忽略，
 *       忽略后只购买不冲突的日期</li>
 * </ol>
 */
@Slf4j
@Service
public class CptHuabiaoBlacklistFilter extends AbstractCheckFilter<CptBizObject> {
    @Autowired
    private ResourceFacade resourceFacade;
    @Autowired
    private QuestionCheckService questionCheckService;
    @Autowired
    private WhiteListService whiteListService;

    @Override
    public CheckResult<CptBizObject> check(Long userId, Long opUid, CptBizObject model) {
        log.info("CptHuabiaoBlacklistFilter check, userId: {}, opUid: {}, model: {}", userId, opUid, JsonUtils.toJson(model));
        CheckResult<CptBizObject> checkResult = CheckResult.of(model);
        String keyword = model.getKeyword().trim();
        List<String> questions = Lists.newArrayList(keyword);

        // 先检查是否命中账户黑名单
        if (whiteListService.isInWhiteList(model.getAccountId(), WhiteListType.HUABIAO_USER_ID_BLACKLIST)) {
            checkResult.setError(new BizError(ErrorCode.CPT_QUESTION_HUABIAO_USER_ID_BLOCKED));
            return checkResult;
        }

        // 是否命中华表关键词黑名单
        Map<String, Boolean> hitEqual = questionCheckService.checkQuestionHitKeywordBlackList(
                questions, DecisionWordType.HUABIAO, HitBlackListMode.EQUAL);
        if (hitEqual.getOrDefault(keyword, false)) {
            checkResult.setError(new BizError(ErrorCode.CPT_QUESTION_CONFLICT_HUABIAO_BLACK_LIST));
            return checkResult;
        }

        // 是否命中华表关键词黑名单（模糊匹配）
        Map<String, String> hitLike = questionCheckService.checkKeywordBlackList(
                questions, DecisionWordType.HUABIAO_LIKE, HitBlackListMode.LIKE);
        if (StringUtils.isNotBlank(hitLike.get(keyword))) {
            checkResult.setError(BizError.getBizError(ErrorCode.CPT_QUESTION_CONFLICT_HUABIAO_BLACK_LIST_LIKE,
                    ErrorCode.CPT_QUESTION_CONFLICT_HUABIAO_BLACK_LIST_LIKE.getMsg() + String.format("（%s）", hitLike.get(keyword))));
            return checkResult;
        }

        // 是否与品专在华表的买词冲突
        Map<String, WordConflictDto> conflictMap = resourceFacade.queryHuabiaoQueriesConflict(
                questions, model.getStartDate(), model.getEndDate());
        WordConflictDto conflictDto = conflictMap.get(keyword.toLowerCase(Locale.ROOT));
        if (conflictDto == null || !Boolean.TRUE.equals(conflictDto.getIsConflict())) {
            return checkResult;
        }
        List<CptDateRange> occupied = conflictDto.getConflictIntervals().stream()
                .map(i -> new CptDateRange(i.getStartDate(), i.getEndDate()))
                .collect(Collectors.toList());
        List<CptDateRange> available = CptDateRange.subtract(model.getAvailableRanges(), occupied);
        if (available.isEmpty()) {
            checkResult.setError(new BizError(ErrorCode.CPT_QUESTION_CONFLICT_HUABIAO));
            return checkResult;
        }
        String conflictPeriods = CptDateRange.join(CptDateRange.intersect(model.getAvailableRanges(), occupied));
        if (conflictPeriods.isEmpty()) {
            return checkResult;
        }
        if (!model.isIgnoreConflict()) {
            // 部分冲突时，可以选择忽略并提交
            checkResult.setError(BizError.getBizError(ErrorCode.CPT_QUESTION_CONFLICT_HUABIAO_PARTIAL,
                    "包断词与品专华表买词部分时段冲突，冲突时段：" + conflictPeriods));
            return checkResult;
        }
        log.info("ignore huabiao partial conflict, keyword: {}, conflict: {}, available: {}", keyword, conflictPeriods,
                CptDateRange.join(available));
        model.getIgnoredConflicts().add("华表冲突 " + conflictPeriods);
        model.setAvailableRanges(available);
        return checkResult;
    }
}
