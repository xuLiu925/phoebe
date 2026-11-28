package com.rebuild.phoebe.domain.service.question;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.rebuild.phoebe.domain.entity.DecisionWord;
import com.rebuild.phoebe.domain.enums.DecisionWordType;
import com.rebuild.phoebe.domain.enums.HitBlackListMode;
import com.rebuild.phoebe.domain.mapper.DecisionWordMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 问题命中关键词黑名单检查。比较时忽略大小写与首尾空白。
 */
@Service
public class QuestionCheckService {
    @Autowired
    private DecisionWordMapper decisionWordMapper;

    /** 问题 → 是否命中。 */
    public Map<String, Boolean> checkQuestionHitKeywordBlackList(List<String> questions, DecisionWordType type,
                                                                  HitBlackListMode mode) {
        Map<String, String> hit = checkKeywordBlackList(questions, type, mode);
        Map<String, Boolean> result = new LinkedHashMap<>();
        questions.forEach(q -> result.put(q, hit.get(q) != null));
        return result;
    }

    /** 问题 → 命中的黑名单词（未命中不放入）。 */
    public Map<String, String> checkKeywordBlackList(List<String> questions, DecisionWordType type,
                                                     HitBlackListMode mode) {
        List<String> words = decisionWordMapper.selectList(new LambdaQueryWrapper<DecisionWord>()
                        .eq(DecisionWord::getType, type))
                .stream().map(w -> norm(w.getWord())).filter(w -> !w.isEmpty()).collect(Collectors.toList());
        Map<String, String> result = new LinkedHashMap<>();
        for (String q : questions) {
            String nq = norm(q);
            for (String w : words) {
                boolean hit = mode == HitBlackListMode.EQUAL ? nq.equals(w) : nq.contains(w);
                if (hit) {
                    result.put(q, w);
                    break;
                }
            }
        }
        return result;
    }

    private static String norm(String s) {
        return s == null ? "" : s.trim().toLowerCase(Locale.ROOT);
    }
}
