package com.rebuild.phoebe.domain.service.cpt;

import com.github.houbb.opencc4j.util.ZhConverterUtil;
import com.rebuild.phoebe.common.BizException;
import com.rebuild.phoebe.common.TextRules;
import com.rebuild.phoebe.domain.api.resource.ResourceFacade;
import com.rebuild.phoebe.domain.api.resource.WordConflictDto;
import com.rebuild.phoebe.domain.config.PhoebeRules;
import com.rebuild.phoebe.domain.enums.DecisionWordType;
import com.rebuild.phoebe.domain.enums.HitBlackListMode;
import com.rebuild.phoebe.domain.enums.WhiteListType;
import com.rebuild.phoebe.domain.service.question.QuestionCheckService;
import com.rebuild.phoebe.domain.service.whitelist.WhiteListService;
import com.rebuild.phoebe.domain.validate.dto.CptDateRange;
import com.rebuild.phoebe.domain.validate.filter.cpt.CptKeywordDuplicateFilter;
import com.rebuild.phoebe.domain.validate.filter.cpt.CptKeywordLengthFilter;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

/**
 * 可售卖词查询工具（对应原项目“可售卖问题查询工具”）。
 * <p>
 * 一次输入多个词（换行或逗号分隔），对每个词给出：是否与其他 CPT 订单冲突、是否与品专华表冲突、
 * 去掉两类冲突后的可售时段、是否命中账户黑名单 / 关键词黑名单、是否为不在白名单里的短词。
 * 短词或命中黑名单时不给可售时段。
 */
@Slf4j
@Service
public class CptQuestionToolService {
    private static final String QUESTION_SPLITTER = "[\\n,，;；]+";
    private static final int MAX_QUESTIONS = 100;

    @Autowired
    private CptKeywordDuplicateFilter cptKeywordDuplicateFilter;
    @Autowired
    private ResourceFacade resourceFacade;
    @Autowired
    private QuestionCheckService questionCheckService;
    @Autowired
    private WhiteListService whiteListService;
    @Autowired
    private PhoebeRules rules;

    @Data
    public static class CptQuestionCoverRangeVo {
        private Integer id;
        private String questionText;
        private Boolean isConflict;
        private Boolean isConflictWithHuabiao;
        private List<String> huabiaoConflictIntervals = new ArrayList<>();
        private List<CptDateRange> availableRanges = new ArrayList<>();
        /** 可售时段文本，逗号分隔；不可售为空串。 */
        private String timeRange;
        private Boolean isHitAccountBlackList;
        private Boolean isHitQueryBlackList;
        private List<String> blackKeywords = new ArrayList<>();
        /** 是短词且不在短词白名单（不可售）。 */
        private Boolean isNotShortKeywordsWhite;
        /** 包含无法用 GBK 表示的字符（不能售卖，原项目曾误判成短词）。 */
        private Boolean hasIllegalChar;
    }

    public List<CptQuestionCoverRangeVo> queryCptQuestionCoverRanges(Long accountId, String questionText,
                                                                     LocalDate start, LocalDate end) {
        if (StringUtils.isBlank(questionText)) {
            throw BizException.badRequest("请输入要查询的词");
        }
        if (start == null || end == null || end.isBefore(start)) {
            throw BizException.badRequest("请选择正确的查询日期");
        }
        AtomicInteger counter = new AtomicInteger(0);
        List<CptQuestionCoverRangeVo> result = Arrays.stream(questionText.split(QUESTION_SPLITTER))
                .map(TextRules::normalizeSpaces)
                .filter(StringUtils::isNotBlank)
                .map(ZhConverterUtil::toSimple)
                .distinct()
                .limit(MAX_QUESTIONS)
                .map(title -> {
                    // 检查是否与其他 CPT 订单的时段冲突
                    String norm = TextRules.normalizeKeyword(title);
                    List<CptDateRange> occupied = cptKeywordDuplicateFilter.getOccupiedRanges(norm).stream()
                            .filter(r -> r.overlaps(new CptDateRange(start, end)))
                            .collect(Collectors.toList());
                    CptQuestionCoverRangeVo vo = new CptQuestionCoverRangeVo();
                    vo.setId(counter.incrementAndGet());
                    vo.setQuestionText(title);
                    vo.setIsConflict(!occupied.isEmpty());
                    vo.setAvailableRanges(CptDateRange.calculateAvailableRanges(start, end, occupied));
                    return vo;
                })
                .collect(Collectors.toList());
        List<String> questions = result.stream().map(CptQuestionCoverRangeVo::getQuestionText).collect(Collectors.toList());

        // 检查是否与品专华表买词冲突（华表冲突按小写比较）；可售时段同时剔除 CPT 与华表
        Map<String, WordConflictDto> huabiao = resourceFacade.queryHuabiaoQueriesConflict(questions, start, end);
        result.forEach(q -> {
            WordConflictDto dto = huabiao.get(q.getQuestionText().toLowerCase(Locale.ROOT));
            List<CptDateRange> conflictRanges = dto == null ? List.of() : dto.getConflictIntervals().stream()
                    .map(x -> new CptDateRange(x.getStartDate(), x.getEndDate())).collect(Collectors.toList());
            q.setIsConflictWithHuabiao(dto != null && Boolean.TRUE.equals(dto.getIsConflict()));
            q.setHuabiaoConflictIntervals(CptDateRange.intersect(List.of(new CptDateRange(start, end)), conflictRanges)
                    .stream().map(CptDateRange::toDateRangeString).collect(Collectors.toList()));
            q.setAvailableRanges(CptDateRange.subtract(q.getAvailableRanges(), conflictRanges));
        });

        // 检查是否命中华表账户黑名单
        boolean userBlocked = whiteListService.isInWhiteList(accountId, WhiteListType.HUABIAO_USER_ID_BLACKLIST);
        result.forEach(q -> q.setIsHitAccountBlackList(userBlocked));

        // 检查是否命中华表关键词黑名单：先精确，没命中的再模糊
        Map<String, Boolean> hitEqual = questionCheckService.checkQuestionHitKeywordBlackList(
                questions, DecisionWordType.HUABIAO, HitBlackListMode.EQUAL);
        List<String> rest = questions.stream().filter(x -> !hitEqual.getOrDefault(x, false)).collect(Collectors.toList());
        Map<String, String> hitLike = rest.isEmpty() ? Map.of()
                : questionCheckService.checkKeywordBlackList(rest, DecisionWordType.HUABIAO_LIKE, HitBlackListMode.LIKE);

        Set<String> whiteValueSet = new HashSet<>(whiteListService.getWhiteListValues(WhiteListType.CPT_SHORT_KEYWORD_WHITE));
        result.forEach(q -> {
            String t = q.getQuestionText();
            if (hitLike.containsKey(t)) {
                q.getBlackKeywords().add(hitLike.get(t));
            }
            q.setIsHitQueryBlackList(hitEqual.getOrDefault(t, false) || hitLike.containsKey(t));
            int bytes = CptKeywordLengthFilter.lengthInBytes(t);
            q.setHasIllegalChar(bytes < 0);
            boolean isShortNotWhite = bytes >= 0 && bytes < rules.getCptKeywordMinBytes() && !whiteValueSet.contains(t);
            q.setIsNotShortKeywordsWhite(isShortNotWhite);
            boolean sellable = bytes >= 0 && !isShortNotWhite && !userBlocked && !q.getIsHitQueryBlackList();
            q.setTimeRange(sellable ? CptDateRange.join(q.getAvailableRanges()).replace("，", ",") : "");
            if (!sellable) {
                q.setAvailableRanges(new ArrayList<>());
            }
        });
        log.info("queryCptQuestionCoverRanges, accountId: {}, size: {}", accountId, result.size());
        return result;
    }
}
