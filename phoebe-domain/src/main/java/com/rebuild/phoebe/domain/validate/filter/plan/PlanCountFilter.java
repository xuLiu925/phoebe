package com.rebuild.phoebe.domain.validate.filter.plan;

import com.rebuild.phoebe.common.Evidence;
import com.rebuild.phoebe.common.EvidenceLevel;
import com.rebuild.phoebe.domain.config.PhoebeRules;
import com.rebuild.phoebe.domain.repository.PlanRepository;
import com.rebuild.phoebe.domain.validate.base.AbstractCheckFilter;
import com.rebuild.phoebe.domain.validate.base.ErrorCode;
import com.rebuild.phoebe.domain.validate.dto.BizError;
import com.rebuild.phoebe.domain.validate.dto.CheckResult;
import com.rebuild.phoebe.domain.validate.dto.PlanBizObject;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * 计划数量校验（对应原项目 CpcPlanCountFilter）：
 * 同一账户、同一计划类型的未删除计划数加上本批新增数不能超过上限；内部账户不受限制。
 * 新建计划才校验（id 为空）。
 */
@Slf4j
@Component
@Evidence(level = EvidenceLevel.CONFIRMED, note = "按计划类型计数、批量累加、内部账户豁免取自原项目；内部账户 id 为配置项")
public class PlanCountFilter extends AbstractCheckFilter<PlanBizObject> {
    @Autowired
    private PlanRepository planRepository;
    @Autowired
    private PhoebeRules rules;

    @Override
    public Map<Long, CheckResult<PlanBizObject>> check(Long userId, Long opUid, Map<Long, PlanBizObject> bizObjects) {
        Map<Long, CheckResult<PlanBizObject>> result = new LinkedHashMap<>();
        // key：账户 + 计划类型
        Map<String, Integer> key2Count = new HashMap<>();
        for (PlanBizObject model : bizObjects.values()) {
            if (model.getId() != null) {
                continue;
            }
            String key = model.getAccountId() + "#" + model.getPlanType();
            if (!key2Count.containsKey(key)) {
                int cnt = (int) planRepository.countByAccountIdAndPlanType(model.getAccountId(), model.getPlanType());
                key2Count.put(key, cnt + 1);
            } else {
                key2Count.put(key, key2Count.get(key) + 1);
            }
        }

        // 验证计划数量是否超过限制
        Set<String> fullKeys = new HashSet<>();
        key2Count.forEach((key, cnt) -> {
            Long accountId = Long.valueOf(key.substring(0, key.indexOf('#')));
            if (cnt > rules.getMaxPlansPerAccount() && !rules.getInnerAccountIds().contains(accountId)) {
                fullKeys.add(key);
            }
        });

        for (Map.Entry<Long, PlanBizObject> entry : bizObjects.entrySet()) {
            PlanBizObject model = entry.getValue();
            CheckResult<PlanBizObject> checkResult = CheckResult.of(model);
            if (model.getId() == null && fullKeys.contains(model.getAccountId() + "#" + model.getPlanType())) {
                checkResult.setError(BizError.getBizError(ErrorCode.PLAN_TOO_MANY, String.format("%s（每个账户每种计划类型最多 %d 个）",
                        ErrorCode.PLAN_TOO_MANY.getMsg(), rules.getMaxPlansPerAccount())));
            }
            result.put(entry.getKey(), checkResult);
        }
        return result;
    }

    @Override
    public CheckResult<PlanBizObject> check(Long userId, Long opUid, PlanBizObject model) {
        Map<Long, PlanBizObject> bizObjects = new HashMap<>();
        bizObjects.put(1L, model);
        return check(userId, opUid, bizObjects).get(1L);
    }
}
