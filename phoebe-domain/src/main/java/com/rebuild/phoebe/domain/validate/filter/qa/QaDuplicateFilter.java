package com.rebuild.phoebe.domain.validate.filter.qa;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.rebuild.phoebe.domain.entity.QuestionAnswer;
import com.rebuild.phoebe.domain.mapper.QuestionAnswerMapper;
import com.rebuild.phoebe.domain.validate.base.AbstractCheckFilter;
import com.rebuild.phoebe.domain.validate.base.ErrorCode;
import com.rebuild.phoebe.domain.validate.dto.BizError;
import com.rebuild.phoebe.domain.validate.dto.CheckResult;
import com.rebuild.phoebe.domain.validate.dto.QaBizObject;
import com.google.common.collect.ArrayListMultimap;
import com.google.common.collect.Maps;
import com.google.common.collect.Multimap;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 问题重复校验：同一单元内问题不能重复；同一批提交内问题也不能重复（第二次出现即报错）。
 */
@Service
public class QaDuplicateFilter extends AbstractCheckFilter<QaBizObject> {
    @Autowired
    private QuestionAnswerMapper qaMapper;

    @Override
    public Map<Long, CheckResult<QaBizObject>> check(Long userId, Long opUid, Map<Long, QaBizObject> bizObjects) {
        Map<Long, CheckResult<QaBizObject>> result = new LinkedHashMap<>();
        Set<String> titleSet = new HashSet<>();
        Map<Long, Multimap<String, Long>> unitId2Title = Maps.newHashMap();

        List<Long> unitIds = bizObjects.values().stream()
                .map(QaBizObject::getUnitId)
                .filter(Objects::nonNull)
                .distinct()
                .collect(Collectors.toList());
        for (Long unitId : unitIds) {
            Multimap<String, Long> title2Id = ArrayListMultimap.create();
            qaMapper.selectList(new LambdaQueryWrapper<QuestionAnswer>()
                            .select(QuestionAnswer::getId, QuestionAnswer::getQuestion)
                            .eq(QuestionAnswer::getUnitId, unitId))
                    .forEach(qa -> title2Id.put(qa.getQuestion(), qa.getId()));
            unitId2Title.put(unitId, title2Id);
        }

        for (Map.Entry<Long, QaBizObject> entry : bizObjects.entrySet()) {
            QaBizObject model = entry.getValue();
            int dupCnt = 0;
            if (model.getQuestion() != null) {
                String key = model.getUnitId() + "#" + model.getQuestion();
                if (titleSet.add(key)) {
                    Multimap<String, Long> title2Id = unitId2Title.get(model.getUnitId());
                    if (title2Id != null && title2Id.containsKey(model.getQuestion())) {
                        dupCnt = (int) title2Id.get(model.getQuestion()).stream()
                                .filter(id -> !id.equals(model.getId()))
                                .count();
                    }
                } else {
                    dupCnt = 1;
                }
            }
            CheckResult<QaBizObject> checkResult = CheckResult.of(model);
            if (dupCnt > 0) {
                checkResult.setError(BizError.getBizError(ErrorCode.IDEA_TITLE_DUPLICAT_ERROR));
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
