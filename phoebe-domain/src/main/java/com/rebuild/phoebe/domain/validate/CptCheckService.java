package com.rebuild.phoebe.domain.validate;

import com.google.common.collect.Lists;
import com.rebuild.phoebe.common.BizException;
import com.rebuild.phoebe.common.ErrorCode;
import com.rebuild.phoebe.common.UserContext;
import com.rebuild.phoebe.domain.validate.base.CheckFilterChain;
import com.rebuild.phoebe.domain.validate.dto.CheckResult;
import com.rebuild.phoebe.domain.validate.dto.CptBizObject;
import com.rebuild.phoebe.domain.validate.dto.CptDateRange;
import com.rebuild.phoebe.domain.validate.filter.cpt.CptHuabiaoBlacklistFilter;
import com.rebuild.phoebe.domain.validate.filter.cpt.CptKeywordDuplicateFilter;
import com.rebuild.phoebe.domain.validate.filter.cpt.CptKeywordLengthFilter;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * CPT 下单校验入口：词长度 → 华表（账户黑名单 / 关键词黑名单 / 品专华表冲突）→ 与其他 CPT 订单冲突。
 */
@Service
public class CptCheckService {
    /** 部分冲突的错误码：前端据此提示“忽略冲突，只购买可用日期”。 */
    public static final int PARTIAL_CONFLICT = ErrorCode.ILLEGAL_STATE;

    @Autowired
    private CptKeywordLengthFilter cptKeywordLengthFilter;
    @Autowired
    private CptHuabiaoBlacklistFilter cptHuabiaoBlacklistFilter;
    @Autowired
    private CptKeywordDuplicateFilter cptKeywordDuplicateFilter;

    private CheckFilterChain<CptBizObject> chain;

    @PostConstruct
    public void init() {
        chain = new CheckFilterChain<>(cptKeywordLengthFilter, cptHuabiaoBlacklistFilter, cptKeywordDuplicateFilter);
    }

    public CheckResult<CptBizObject> check(CptBizObject model) {
        model.setAvailableRanges(Lists.newArrayList(new CptDateRange(model.getStartDate(), model.getEndDate())));
        return chain.check(model.getAccountId(), UserContext.userIdOrNull(), model);
    }

    public CptBizObject checkOrThrow(CptBizObject model) {
        CheckResult<CptBizObject> r = check(model);
        if (!r.isPassed()) {
            throw new BizException(ErrorCode.ILLEGAL_STATE, r.getError().getMsg());
        }
        return r.getData();
    }
}
