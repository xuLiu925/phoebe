package com.rebuild.phoebe.domain.validate.filter.qa;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.rebuild.phoebe.domain.config.PhoebeRules;
import com.rebuild.phoebe.domain.entity.QuestionAnswer;
import com.rebuild.phoebe.domain.enums.QaSource;
import com.rebuild.phoebe.domain.mapper.QuestionAnswerMapper;
import com.rebuild.phoebe.domain.validate.base.AbstractCheckFilter;
import com.rebuild.phoebe.domain.validate.base.ErrorCode;
import com.rebuild.phoebe.domain.validate.dto.BizError;
import com.rebuild.phoebe.domain.validate.dto.CheckResult;
import com.rebuild.phoebe.domain.validate.dto.QaBizObject;
import com.google.common.collect.Maps;
import com.google.common.collect.Sets;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * 单元下问答数量校验（批量感知）。
 * <p>
 * 同一批里属于同一单元的新问答累加计数；超过上限时，该单元在这一批里的新问答全部报错
 * （与原项目一致：不是“前 N 条成功、后面失败”）。Excel 批量上传使用单独的上限配置。
 * 编辑已有问答（id 不为空）不占新名额。
 */
@Service
public class QaCountFilter extends AbstractCheckFilter<QaBizObject> {
    @Autowired
    private QuestionAnswerMapper qaMapper;
    @Autowired
    private PhoebeRules rules;

    @Override
    public Map<Long, CheckResult<QaBizObject>> check(Long userId, Long opUid, Map<Long, QaBizObject> bizObjects) {
        Map<Long, CheckResult<QaBizObject>> result = new LinkedHashMap<>();
        Map<Long, Integer> unitIdToCount = Maps.newHashMap();
        Set<Long> bigSizeUnitIds = Sets.newHashSet();

        for (Map.Entry<Long, QaBizObject> entry : bizObjects.entrySet()) {
            QaBizObject model = entry.getValue();
            Long unitId = model.getUnitId();
            if (unitId == null || unitId <= 0) {
                CheckResult<QaBizObject> checkResult = CheckResult.of(model);
                checkResult.setError(BizError.getBizError(ErrorCode.PARAM_ERROR));
                result.put(entry.getKey(), checkResult);
                continue;
            }
            if (QaSource.EXCEL == model.getSource()) {
                bigSizeUnitIds.add(unitId);
            }
            if (model.getId() != null) {
                continue;
            }
            if (!unitIdToCount.containsKey(unitId)) {
                long cnt = qaMapper.selectCount(new LambdaQueryWrapper<QuestionAnswer>()
                        .eq(QuestionAnswer::getUnitId, unitId));
                unitIdToCount.put(unitId, (int) cnt + 1);
            } else {
                unitIdToCount.put(unitId, unitIdToCount.get(unitId) + 1);
            }
        }

        Set<Long> fullUnitIds = Sets.newHashSet();
        for (Map.Entry<Long, Integer> e : unitIdToCount.entrySet()) {
            int maxSize = bigSizeUnitIds.contains(e.getKey()) ? rules.getMaxQasPerUnitBatchImport() : rules.getMaxQasPerUnit();
            if (e.getValue() > maxSize) {
                fullUnitIds.add(e.getKey());
            }
        }

        for (Map.Entry<Long, QaBizObject> entry : bizObjects.entrySet()) {
            if (result.containsKey(entry.getKey())) {
                continue;
            }
            QaBizObject model = entry.getValue();
            CheckResult<QaBizObject> checkResult = CheckResult.of(model);
            if (model.getId() == null && fullUnitIds.contains(model.getUnitId())) {
                int maxSize = bigSizeUnitIds.contains(model.getUnitId()) ? rules.getMaxQasPerUnitBatchImport() : rules.getMaxQasPerUnit();
                checkResult.setError(BizError.getBizError(ErrorCode.IDEA_TOO_MANY, "每个单元最多 " + maxSize + " 条问答"));
            }
            result.put(entry.getKey(), checkResult);
        }
        return result;
    }

    @Override
    public CheckResult<QaBizObject> check(Long userId, Long opUid, QaBizObject model) {
        Map<Long, QaBizObject> bizObjects = new LinkedHashMap<>();
        bizObjects.put(1L, model);
        return check(userId, opUid, bizObjects).get(1L);
    }
}
