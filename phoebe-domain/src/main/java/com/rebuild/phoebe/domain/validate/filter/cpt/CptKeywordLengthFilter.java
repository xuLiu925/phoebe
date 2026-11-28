package com.rebuild.phoebe.domain.validate.filter.cpt;

import com.rebuild.phoebe.domain.config.PhoebeRules;
import com.rebuild.phoebe.domain.enums.WhiteListType;
import com.rebuild.phoebe.domain.service.whitelist.WhiteListService;
import com.rebuild.phoebe.domain.validate.base.AbstractCheckFilter;
import com.rebuild.phoebe.domain.validate.base.ErrorCode;
import com.rebuild.phoebe.domain.validate.dto.BizError;
import com.rebuild.phoebe.domain.validate.dto.CheckResult;
import com.rebuild.phoebe.domain.validate.dto.CptBizObject;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.nio.charset.Charset;

/**
 * CPT 词长度校验：按 GBK 字节数计算（汉字 2 字节），不足最小字节数时拒绝；
 * 在“CPT 短词白名单”里的词不受限制。
 */
@Service
public class CptKeywordLengthFilter extends AbstractCheckFilter<CptBizObject> {
    private static final Charset GBK = Charset.forName("GBK");

    @Autowired
    private PhoebeRules rules;
    @Autowired
    private WhiteListService whiteListService;

    @Override
    public CheckResult<CptBizObject> check(Long userId, Long opUid, CptBizObject model) {
        CheckResult<CptBizObject> checkResult = CheckResult.of(model);
        String keyword = model.getKeyword() == null ? "" : model.getKeyword().trim();
        if (lengthInBytes(keyword) < rules.getCptKeywordMinBytes()
                && !whiteListService.isInWhiteList(keyword, WhiteListType.CPT_SHORT_KEYWORD_WHITE)) {
            checkResult.setError(BizError.getBizError(ErrorCode.CPT_IDEA_TITLE_LENGTH,
                    "包断词至少 " + rules.getCptKeywordMinBytes() + " 个字节（汉字计2个字节），短词需加入短词白名单"));
        }
        return checkResult;
    }

    public static int lengthInBytes(String s) {
        return s == null ? 0 : s.getBytes(GBK).length;
    }
}
