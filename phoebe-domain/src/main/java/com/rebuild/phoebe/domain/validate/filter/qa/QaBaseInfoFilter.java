package com.rebuild.phoebe.domain.validate.filter.qa;

import com.github.houbb.opencc4j.util.ZhConverterUtil;
import com.rebuild.phoebe.domain.config.PhoebeRules;
import com.rebuild.phoebe.domain.entity.Plan;
import com.rebuild.phoebe.domain.enums.QaSource;
import com.rebuild.phoebe.domain.repository.PlanRepository;
import com.rebuild.phoebe.domain.validate.base.AbstractCheckFilter;
import com.rebuild.phoebe.domain.validate.base.ErrorCode;
import com.rebuild.phoebe.domain.validate.dto.BizError;
import com.rebuild.phoebe.domain.validate.dto.CheckResult;
import com.rebuild.phoebe.domain.validate.dto.QaBizObject;
import com.google.common.collect.Sets;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import com.rebuild.phoebe.domain.service.eventtrack.EventTrackCtx;
import com.rebuild.phoebe.domain.service.eventtrack.EventTrackService;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 问答基础信息校验（第一个过滤器，同时负责预处理）。
 * <ol>
 *   <li>问题：换行/制表符/全角空格转空格，合并连续空白；含繁体字时转为简体</li>
 *   <li>答案：去掉 \0、&amp;nbsp;，合并连续空白</li>
 *   <li>问题不能为空、感叹号不能超过 2 个</li>
 *   <li>答案不能出现 2 个连续标点（, ， 。 ? ？ ! ！ 、）</li>
 *   <li>答案 HTML 校验：只允许基础排版标签，不允许链接；优质问答、导入问答不做 HTML 校验</li>
 *   <li>移动出价校验：出价 × 计划移动出价比例需落在出价范围内</li>
 * </ol>
 */
@Slf4j
@Service
public class QaBaseInfoFilter extends AbstractCheckFilter<QaBizObject> {
    private static final String ANSWER_OVERLAP_PATTERN = "[,，。?？!！、]{2}";
    private static final Pattern TAG_PATTERN = Pattern.compile("<\\s*/?\\s*([a-zA-Z0-9]+)([^>]*)>");
    private static final Set<String> ALLOWED_TAGS = Sets.newHashSet(
            "p", "br", "b", "strong", "i", "em", "u", "ul", "ol", "li", "span", "div", "h3", "h4", "img");
    /** 不做 HTML 校验的来源（对应原项目“自动挖掘问答 / UGC 精选问答”）[I]。 */
    private static final Set<QaSource> SKIP_HTML_CHECK_SOURCES = Sets.newHashSet(QaSource.QUALITY, QaSource.IMPORT);

    @Autowired
    private PlanRepository planRepository;
    @Autowired
    private PhoebeRules rules;
    @Autowired
    private EventTrackService eventTrackService;

    @Override
    public CheckResult<QaBizObject> check(Long userId, Long opUid, QaBizObject model) {
        CheckResult<QaBizObject> checkResult = CheckResult.of(model);

        if (model.getQuestion() != null) {
            String processedTitle = model.getQuestion().replaceAll("[\n\r\t]", " ").replace("　", " ")
                    .replaceAll("\\s+", " ").trim();
            if (ZhConverterUtil.containsTraditional(processedTitle)) {
                String simpleTitle = ZhConverterUtil.toSimple(processedTitle);
                log.info("convert traditional question to simple, userId: {}, old: {}, new: {}",
                        userId, processedTitle, simpleTitle);
                eventTrackService.sendEventTrackCtx(EventTrackCtx.builder()
                        .eventType(EventTrackCtx.TYPE_IDEA)
                        .eventStage(EventTrackCtx.STAGE_PREPROCESS)
                        .aderId(userId)
                        .bizId(model.getId() != null ? model.getId() : 0)
                        .detail(Map.of("preprocessType", "CONVERT_TRADITIONAL_TO_SIMPLE",
                                "oldTitle", processedTitle, "newTitle", simpleTitle))
                        .build());
                model.setQuestion(simpleTitle);
            } else {
                model.setQuestion(processedTitle);
            }
        }

        if (model.getAnswer() != null) {
            model.setAnswer(model.getAnswer().replace("\0", "").replace("&nbsp;", " ").replace("　", " ")
                    .replaceAll("\\s+", " ").trim());
        }

        if (model.getBid() != null && !checkWisePrice(checkResult, model.getPlanId(), model.getBid())) {
            return checkResult;
        }
        if (model.getQuestion() != null && !checkTitle(checkResult, model.getQuestion())) {
            return checkResult;
        }
        if (model.getAnswer() != null) {
            checkAnswer(checkResult, model.getAnswer(), model.getSource());
        }
        return checkResult;
    }

    protected boolean checkTitle(CheckResult<QaBizObject> checkResult, String title) {
        if (StringUtils.isBlank(title)) {
            checkResult.setError(BizError.getBizError(ErrorCode.IDEA_TITLE_LENGTH_ERROR));
            return false;
        }
        if (checkExclamationDuplication(title)) {
            checkResult.setError(BizError.getBizError(ErrorCode.IDEA_TITLE_EXCLAM_ERROR));
            return false;
        }
        return true;
    }

    protected boolean checkAnswer(CheckResult<QaBizObject> checkResult, String answer, QaSource source) {
        if (StringUtils.isBlank(answer)) {
            checkResult.setError(BizError.getBizError(ErrorCode.IDEA_ANSWER_LENGTH_ERROR));
            return false;
        }
        if (checkPunctuationOverLap(answer, ANSWER_OVERLAP_PATTERN)) {
            checkResult.setError(BizError.getBizError(ErrorCode.IDEA_ANSWER_DOUBLE_EXCLAM_ERROR, "答案" +
                    ErrorCode.IDEA_ANSWER_DOUBLE_EXCLAM_ERROR.getMsg()));
            return false;
        }
        // ------HTML校验---------
        if (source != null && SKIP_HTML_CHECK_SOURCES.contains(source)) {
            return true;
        }
        if (checkAnswerHtmlTag(answer)) {
            return true;
        }
        checkResult.setError(BizError.getBizError(ErrorCode.IDEA_ANSWER_URL_ERROR));
        return false;
    }

    protected boolean checkPunctuationOverLap(String answer, String regx) {
        return Pattern.compile(regx).matcher(answer).find();
    }

    protected boolean checkExclamationDuplication(String title) {
        int count = 0;
        for (int i = 0; i < title.length(); i++) {
            if (title.charAt(i) == '!' || title.charAt(i) == '！') {
                count++;
            }
            if (count > 2) {
                return true;
            }
        }
        return false;
    }

    /** 只允许白名单内的排版标签；不允许 a 标签、href、javascript、事件属性 [I]。 */
    static boolean checkAnswerHtmlTag(String answer) {
        Matcher m = TAG_PATTERN.matcher(answer);
        while (m.find()) {
            String tag = m.group(1).toLowerCase(Locale.ROOT);
            String attrs = m.group(2).toLowerCase(Locale.ROOT);
            if (!ALLOWED_TAGS.contains(tag)) {
                return false;
            }
            if (attrs.contains("href") || attrs.contains("javascript:") || attrs.matches(".*\\son\\w+\\s*=.*")) {
                return false;
            }
        }
        return true;
    }

    private boolean checkWisePrice(CheckResult<QaBizObject> checkResult, Long planId, BigDecimal price) {
        Plan plan = planId == null ? null : planRepository.findById(planId).orElse(null);
        // CPM 计划最低出价不同
        BigDecimal minPrice = rules.bidMinOf(plan == null ? null : plan.getPlanType());
        if (price.compareTo(minPrice) < 0 || price.compareTo(rules.getBidMax()) > 0) {
            checkResult.setError(BizError.getBizError(ErrorCode.IDEA_BID_RANGE_ERROR,
                    "出价需在 " + minPrice + "~" + rules.getBidMax() + " 元之间"));
            return false;
        }
        if (plan == null || plan.getMobileBidRatio() == null) {
            return true;
        }
        BigDecimal wisePrice = price.multiply(plan.getMobileBidRatio());
        if (wisePrice.compareTo(minPrice) < 0 || wisePrice.compareTo(rules.getBidMax()) > 0) {
            checkResult.setError(BizError.getBizError(ErrorCode.IDEA_WISE_BID_CHECK_FAIL,
                    String.format("出价 %s × 移动出价比例 %s = %s，超出 %s~%s 元", price, plan.getMobileBidRatio(),
                            wisePrice.stripTrailingZeros().toPlainString(), minPrice, rules.getBidMax())));
            return false;
        }
        return true;
    }
}
