package com.rebuild.phoebe.domain.validate;

import com.rebuild.phoebe.common.BizException;
import com.rebuild.phoebe.common.ErrorCode;
import com.rebuild.phoebe.common.UserContext;
import com.rebuild.phoebe.domain.validate.base.CheckFilterChain;
import com.rebuild.phoebe.domain.validate.dto.CheckResult;
import com.rebuild.phoebe.domain.validate.dto.PlanBizObject;
import com.rebuild.phoebe.domain.validate.filter.plan.PlanCountFilter;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/** 计划校验链（对应原项目计划 validate 模块）。 */
@Service
public class PlanCheckService {
    @Autowired
    private PlanCountFilter planCountFilter;

    private CheckFilterChain<PlanBizObject> chain;

    @PostConstruct
    public void init() {
        chain = new CheckFilterChain<>(planCountFilter);
    }

    public PlanBizObject checkOrThrow(PlanBizObject model) {
        CheckResult<PlanBizObject> r = chain.check(model.getAccountId(), UserContext.userIdOrNull(), model);
        if (!r.isPassed()) {
            throw new BizException(ErrorCode.LIMIT_EXCEEDED, r.getError().getMsg());
        }
        return r.getData();
    }
}
