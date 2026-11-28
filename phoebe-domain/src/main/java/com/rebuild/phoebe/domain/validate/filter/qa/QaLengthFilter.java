package com.rebuild.phoebe.domain.validate.filter.qa;

import com.rebuild.phoebe.common.TextRules;
import com.rebuild.phoebe.domain.config.PhoebeRules;
import com.rebuild.phoebe.domain.validate.base.AbstractCheckFilter;
import com.rebuild.phoebe.domain.validate.base.ErrorCode;
import com.rebuild.phoebe.domain.validate.dto.BizError;
import com.rebuild.phoebe.domain.validate.dto.CheckResult;
import com.rebuild.phoebe.domain.validate.dto.QaBizObject;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * 问答长度与连续标点校验（汉字计 2 个字符；答案去掉 HTML 后计数）[P:A]。
 */
@Service
public class QaLengthFilter extends AbstractCheckFilter<QaBizObject> {
    @Autowired
    private PhoebeRules rules;

    @Override
    public CheckResult<QaBizObject> check(Long userId, Long opUid, QaBizObject model) {
        CheckResult<QaBizObject> checkResult = CheckResult.of(model);
        if (model.getQuestion() != null) {
            int n = TextRules.countChars(model.getQuestion());
            if (n < rules.getQuestionMinChars() || n > rules.getQuestionMaxChars()) {
                checkResult.setError(BizError.getBizError(ErrorCode.IDEA_TITLE_LENGTH_ERROR, String.format(
                        "问题需为 %d~%d 个字符（汉字计2个字符），当前 %d",
                        rules.getQuestionMinChars(), rules.getQuestionMaxChars(), n)));
                return checkResult;
            }
            if (rules.isForbidConsecutivePunct() && TextRules.hasConsecutivePunct(model.getQuestion())) {
                checkResult.setError(BizError.getBizError(ErrorCode.IDEA_ANSWER_DOUBLE_EXCLAM_ERROR,
                        "问题不能包含2个及以上连续标点符号"));
                return checkResult;
            }
        }
        if (model.getAnswer() != null) {
            String plain = TextRules.stripHtml(model.getAnswer());
            int n = TextRules.countChars(plain);
            if (n < rules.getAnswerMinChars() || n > rules.getAnswerMaxChars()) {
                checkResult.setError(BizError.getBizError(ErrorCode.IDEA_ANSWER_LENGTH_ERROR, String.format(
                        "答案需为 %d~%d 个字符（汉字计2个字符），当前 %d",
                        rules.getAnswerMinChars(), rules.getAnswerMaxChars(), n)));
                return checkResult;
            }
            if (rules.isForbidConsecutivePunct() && TextRules.hasConsecutivePunct(plain)) {
                checkResult.setError(BizError.getBizError(ErrorCode.IDEA_ANSWER_DOUBLE_EXCLAM_ERROR,
                        "答案不能包含2个及以上连续标点符号"));
            }
        }
        return checkResult;
    }
}
