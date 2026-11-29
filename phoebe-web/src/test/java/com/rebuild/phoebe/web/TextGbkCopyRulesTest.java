package com.rebuild.phoebe.web;

import com.rebuild.phoebe.common.TextRules;
import com.rebuild.phoebe.domain.dto.PlanRequest;
import com.rebuild.phoebe.domain.dto.QaCopyResult;
import com.rebuild.phoebe.domain.dto.QaRequest;
import com.rebuild.phoebe.domain.dto.UnitRequest;
import com.rebuild.phoebe.domain.entity.Plan;
import com.rebuild.phoebe.domain.enums.AuditStatus;
import com.rebuild.phoebe.domain.enums.PlanType;
import com.rebuild.phoebe.domain.service.PlanService;
import com.rebuild.phoebe.domain.service.QaService;
import com.rebuild.phoebe.domain.service.UnitService;
import com.rebuild.phoebe.domain.service.cpt.CptQuestionToolService;
import com.rebuild.phoebe.domain.validate.CptCheckService;
import com.rebuild.phoebe.domain.validate.dto.CheckResult;
import com.rebuild.phoebe.domain.validate.dto.CptBizObject;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 不间断空格 / 全角空格规范化、GBK 非法字符；复制按状态筛选、转移必须指定问答。 */
@SpringBootTest
@Transactional
class TextGbkCopyRulesTest extends TestSupport {
    @Autowired CptCheckService cptCheckService;
    @Autowired CptQuestionToolService toolService;
    @Autowired PlanService planService;
    @Autowired UnitService unitService;
    @Autowired QaService qaService;

    private CptBizObject biz(String keyword) {
        CptBizObject b = new CptBizObject();
        b.setAccountId(1L);
        b.setKeyword(keyword);
        b.setKeywordNorm(TextRules.normalizeKeyword(keyword));
        b.setStartDate(LocalDate.now().plusDays(20));
        b.setEndDate(LocalDate.now().plusDays(21));
        return b;
    }

    @Test
    void spacesAreNormalizedAndNonGbkCharsRejected() {
        // 带不间断空格、全角空格的同一个词归一化后相同（独占冲突检查不会漏）
        assertThat(TextRules.normalizeKeyword("面霜 保湿　推荐")).isEqualTo(TextRules.normalizeKeyword("面霜保湿推荐"));
        assertThat(TextRules.normalizeSpaces("　眼霜 测试 ")).isEqualTo("眼霜 测试");
        assertThat(TextRules.firstNonGbkChar("眼霜测试")).isEqualTo(-1);
        assertThat(TextRules.firstNonGbkChar("眼霜😀")).isEqualTo(2);
        assertThatThrownBy(() -> TextRules.gbkLength("眼霜😀")).hasMessageContaining("U+1F600");
        assertThat(TextRules.gbkLength("SK")).isEqualTo(2);

        // 开头的不间断空格先规范化再算长度，不会被误判
        CheckResult<CptBizObject> ok = cptCheckService.check(biz(" 测试中文空格"));
        assertThat(ok.isPassed()).isTrue();
        assertThat(ok.getData().getKeyword()).isEqualTo("测试中文空格");
        // 无法用 GBK 表示的字符直接报错，而不是按字节数当成短词
        CheckResult<CptBizObject> bad = cptCheckService.check(biz("眼霜😀测试"));
        assertThat(bad.isPassed()).isFalse();
        assertThat(bad.getError().getMsg()).contains("无法识别的字符").contains("U+1F600");

        List<CptQuestionToolService.CptQuestionCoverRangeVo> vos = toolService.queryCptQuestionCoverRanges(1L,
                "眼霜😀测试\n 面霜测试词", LocalDate.now().plusDays(1), LocalDate.now().plusDays(2));
        assertThat(vos.get(0).getHasIllegalChar()).isTrue();
        assertThat(vos.get(0).getIsNotShortKeywordsWhite()).isFalse();
        assertThat(vos.get(0).getTimeRange()).isEmpty();
        assertThat(vos.get(1).getQuestionText()).isEqualTo("面霜测试词");
        assertThat(vos.get(1).getHasIllegalChar()).isFalse();
    }

    @Test
    void copyFiltersByStatusAndMoveNeedsQaIds() {
        asAdvertiser(1);
        PlanRequest pr = new PlanRequest();
        pr.setName("按状态复制来源");
        pr.setMobileBidRatio(new BigDecimal("1.00"));
        Plan source = planService.create(pr);
        pr.setName("按状态复制目标");
        Plan target = planService.create(pr);
        UnitRequest ur = new UnitRequest();
        ur.setBid(new BigDecimal("1.00"));
        ur.setName("按状态复制来源单元");
        Long su = unitService.create(source.getId(), ur).getId();
        ur.setName("按状态复制目标单元");
        unitService.create(target.getId(), ur);
        QaRequest q = new QaRequest();
        q.setQuestion("眼霜按状态复制测试怎么选？");
        q.setAnswer(QaServiceTest.ANSWER);
        qaService.create(su, q);

        // 新问答待审核：只复制审核通过的，复制 0 条
        QaCopyResult approvedOnly = qaService.copyQas(target.getId(), source.getId(), null, List.of(AuditStatus.APPROVED), null, false);
        assertThat(approvedOnly.getSuccessNumber()).isZero();
        assertThat(approvedOnly.getFailNumber()).isZero();
        QaCopyResult pending = qaService.copyQas(target.getId(), source.getId(), null, List.of(AuditStatus.PENDING), null, false);
        assertThat(pending.getSuccessNumber()).isEqualTo(1);

        assertThatThrownBy(() -> qaService.copyQas(target.getId(), source.getId(), List.of(), true)).hasMessageContaining("问答不能为空");
    }
}
