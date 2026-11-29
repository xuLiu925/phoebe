package com.rebuild.phoebe.domain.validate.filter.cpt;

import com.rebuild.phoebe.common.TextRules;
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
        // 先把不间断空格、全角空格换成半角空格
        String keyword = model.getKeyword() == null ? "" : TextRules.normalizeSpaces(model.getKeyword());
        model.setKeyword(keyword);
        // 无法用 GBK 表示的字符直接报错，不能按字节数误判成短词
        int bad = TextRules.firstNonGbkChar(keyword);
        if (bad >= 0) {
            checkResult.setError(BizError.getBizError(ErrorCode.CPT_IDEA_ILLEGAL_CHAR,
                    String.format("%s（第 %d 个字符 U+%04X）", ErrorCode.CPT_IDEA_ILLEGAL_CHAR.getMsg(), bad + 1, keyword.codePointAt(bad))));
            return checkResult;
        }
        if (lengthInBytes(keyword) < rules.getCptKeywordMinBytes()
                && !whiteListService.isInWhiteList(keyword, WhiteListType.CPT_SHORT_KEYWORD_WHITE)) {
            checkResult.setError(BizError.getBizError(ErrorCode.CPT_IDEA_TITLE_LENGTH,
                    "包断词至少 " + rules.getCptKeywordMinBytes() + " 个字节（汉字计2个字节），短词需加入短词白名单"));
        }
        return checkResult;
    }

    /** GBK 字节数；包含无法表示的字符时返回 -1（调用方需单独处理，不能当成短词）。 */
    public static int lengthInBytes(String s) {
        if (s == null) {
            return 0;
        }
        return TextRules.firstNonGbkChar(s) >= 0 ? -1 : s.getBytes(GBK).length;
    }
}
