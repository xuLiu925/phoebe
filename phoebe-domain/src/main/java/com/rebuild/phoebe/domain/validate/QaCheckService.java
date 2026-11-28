package com.rebuild.phoebe.domain.validate;

import com.rebuild.phoebe.common.BizException;
import com.rebuild.phoebe.common.ErrorCode;
import com.rebuild.phoebe.common.UserContext;
import com.rebuild.phoebe.domain.common.utils.JsonUtils;
import com.rebuild.phoebe.domain.validate.base.CheckFilterChain;
import com.rebuild.phoebe.domain.validate.dto.CheckResult;
import com.rebuild.phoebe.domain.validate.dto.QaBizObject;
import com.rebuild.phoebe.domain.validate.filter.qa.QaBaseInfoFilter;
import com.rebuild.phoebe.domain.validate.filter.qa.QaCountFilter;
import com.rebuild.phoebe.domain.validate.filter.qa.QaDuplicateFilter;
import com.rebuild.phoebe.domain.validate.filter.qa.QaLengthFilter;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.Map;

/**
 * 问答校验入口：基础信息（预处理）→ 长度 → 数量 → 重复。
 */
@Slf4j
@Service
public class QaCheckService {
    @Autowired
    private QaBaseInfoFilter qaBaseInfoFilter;
    @Autowired
    private QaLengthFilter qaLengthFilter;
    @Autowired
    private QaCountFilter qaCountFilter;
    @Autowired
    private QaDuplicateFilter qaDuplicateFilter;

    private CheckFilterChain<QaBizObject> qaChain;

    @PostConstruct
    public void init() {
        qaChain = new CheckFilterChain<>(qaBaseInfoFilter, qaLengthFilter, qaCountFilter, qaDuplicateFilter);
    }

    /** 单条校验，失败抛业务异常；通过后返回预处理过的对象。 */
    public QaBizObject checkOrThrow(QaBizObject model) {
        CheckResult<QaBizObject> r = qaChain.check(model.getAccountId(), UserContext.userIdOrNull(), model);
        if (!r.isPassed()) {
            log.info("qa check failed, model: {}, error: {}", JsonUtils.toJson(model), JsonUtils.toJson(r.getError()));
            throw new BizException(ErrorCode.BAD_REQUEST, r.getError().getMsg());
        }
        return r.getData();
    }

    /** 批量校验（Excel），key 为行号。 */
    public Map<Long, CheckResult<QaBizObject>> check(Long accountId, Map<Long, QaBizObject> bizObjects) {
        return qaChain.check(accountId, UserContext.userIdOrNull(), bizObjects);
    }
}
