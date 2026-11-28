package com.rebuild.phoebe.web;

import com.rebuild.phoebe.domain.dto.ExcelImportResult;
import com.rebuild.phoebe.domain.dto.QaRequest;
import com.rebuild.phoebe.domain.dto.UnitRequest;
import com.rebuild.phoebe.domain.entity.QuestionAnswer;
import com.rebuild.phoebe.domain.entity.Unit;
import com.rebuild.phoebe.domain.enums.QaSource;
import com.rebuild.phoebe.domain.service.QaService;
import com.rebuild.phoebe.domain.service.UnitService;
import com.rebuild.phoebe.domain.validate.QaCheckService;
import com.rebuild.phoebe.domain.validate.dto.CheckResult;
import com.rebuild.phoebe.domain.validate.dto.QaBizObject;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 问答校验过滤链：基础信息（预处理）→ 长度 → 数量 → 重复。
 */
@SpringBootTest
@Transactional
class QaFilterChainTest extends TestSupport {
    static final String ANSWER = QaServiceTest.ANSWER;

    @Autowired QaService qaService;
    @Autowired UnitService unitService;
    @Autowired QaCheckService qaCheckService;

    private QaRequest req(String q, String a) {
        QaRequest r = new QaRequest();
        r.setQuestion(q);
        r.setAnswer(a);
        return r;
    }

    private Unit newUnit() {
        UnitRequest ur = new UnitRequest();
        ur.setName("过滤链单元" + System.nanoTime());
        ur.setBid(new BigDecimal("1.00"));
        return unitService.create(1L, ur); // 计划 1：移动出价比例 1.20
    }

    @Test
    void questionIsNormalizedAndTraditionalConvertedToSimple() {
        asAdvertiser(1);
        QuestionAnswer qa = qaService.create(newUnit().getId(), req("  眼霜\t應該怎麼\n挑選？ ", ANSWER));
        assertThat(qa.getQuestion()).isEqualTo("眼霜 应该怎么 挑选？");
    }

    @Test
    void titleExclamationAndAnswerDoublePunctuation() {
        asAdvertiser(1);
        Long unitId = newUnit().getId();
        assertThatThrownBy(() -> qaService.create(unitId, req("眼霜真的好用!有效!推荐!", ANSWER)))
                .hasMessageContaining("感叹号不能超过2个");
        assertThatThrownBy(() -> qaService.create(unitId, req("眼霜应该怎么挑选？", ANSWER + "真的吗、，")))
                .hasMessageContaining("答案不能包含2个及以上连续标点");
    }

    @Test
    void answerHtmlCheckSkippedForQualitySource() {
        asAdvertiser(1);
        Long unitId = newUnit().getId();
        String withLink = "<p>" + ANSWER + "</p><a href=\"https://x.example.com\">点击购买</a>";
        assertThatThrownBy(() -> qaService.create(unitId, req("眼霜应该怎么挑选？", withLink)))
                .hasMessageContaining("HTML标签或链接");
        QaRequest quality = req("眼霜应该怎么挑选？", withLink);
        quality.setSource(QaSource.QUALITY);
        assertThat(qaService.create(unitId, quality).getId()).isNotNull();
    }

    @Test
    void wiseBidMustStayInRangeAfterMobileRatio() {
        asAdvertiser(1);
        Long unitId = newUnit().getId();
        QaRequest r = req("眼霜应该怎么挑选？", ANSWER);
        r.setBid(new BigDecimal("900.00")); // 900 × 1.20 = 1080 > 999.99
        assertThatThrownBy(() -> qaService.create(unitId, r)).hasMessageContaining("移动出价比例");
        r.setBid(new BigDecimal("800.00")); // 960，通过
        assertThat(qaService.create(unitId, r).getBid()).isEqualByComparingTo("800.00");
    }

    @Test
    void batchCountLimitFailsWholeUnitAndDuplicatesInsideBatch() {
        asAdvertiser(1);
        Unit unit = newUnit();
        Map<Long, QaBizObject> batch = new LinkedHashMap<>();
        for (long i = 1; i <= 3; i++) {
            QaBizObject o = new QaBizObject();
            o.setAccountId(1L);
            o.setPlanId(unit.getPlanId());
            o.setUnitId(unit.getId());
            o.setQuestion(i == 3 ? "眼霜批量问题第1条？" : "眼霜批量问题第" + i + "条？");
            o.setAnswer(ANSWER);
            batch.put(i, o);
        }
        Map<Long, CheckResult<QaBizObject>> r = qaCheckService.check(1L, batch);
        assertThat(r.get(1L).isPassed()).isTrue();
        assertThat(r.get(2L).isPassed()).isTrue();
        assertThat(r.get(3L).getError().getMsg()).contains("已存在相同问题"); // 同一批内重复

        int old = rulesMax();
        setRulesMax(1);
        try {
            Map<Long, CheckResult<QaBizObject>> r2 = qaCheckService.check(1L, batch);
            // 单元一批新增 3 条超过上限 1：这一批该单元的新问答全部报数量超限
            assertThat(r2.values()).allMatch(x -> !x.isPassed() && x.getError().getMsg().contains("最多 1 条"));
        } finally {
            setRulesMax(old);
        }
    }

    @Test
    void excelImportUsesBatchChain() throws Exception {
        asAdvertiser(1);
        Long unitId = newUnit().getId();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (XSSFWorkbook wb = new XSSFWorkbook()) {
            Sheet s = wb.createSheet();
            String[] qs = {"眼霜批量导入第一条？", "眼霜批量导入第二条？", "眼霜批量导入第一条？"};
            for (int i = 0; i < qs.length; i++) {
                Row row = s.createRow(i);
                row.createCell(0).setCellValue(qs[i]);
                row.createCell(1).setCellValue(ANSWER);
            }
            wb.write(out);
        }
        ExcelImportResult result = qaService.importExcel(unitId, new ByteArrayInputStream(out.toByteArray()));
        assertThat(result.getSuccess()).isEqualTo(2);
        assertThat(result.getErrors()).hasSize(1);
        assertThat(result.getErrors().get(0).getRow()).isEqualTo(3);
    }

    @Autowired com.rebuild.phoebe.domain.config.PhoebeRules rules;

    private int rulesMax() {
        return rules.getMaxQasPerUnit();
    }

    private void setRulesMax(int v) {
        rules.setMaxQasPerUnit(v);
    }
}
