package com.rebuild.phoebe.web.task.qa;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.google.common.collect.Lists;
import com.rebuild.phoebe.domain.common.utils.JsonUtils;
import com.rebuild.phoebe.domain.dto.QaAttachInfo;
import com.rebuild.phoebe.domain.entity.QuestionAnswer;
import com.rebuild.phoebe.domain.event.UpdateQaQualityEvent;
import com.rebuild.phoebe.domain.event.listener.UpdateQaQualityListener;
import com.rebuild.phoebe.domain.mapper.QuestionAnswerMapper;
import com.rebuild.phoebe.web.task.ScheduledTask;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * 兜底更新问答质量分。
 * <p>
 * 正常情况下问答审核通过后异步算质量分；这里补算漏掉的：
 * 参数 JSON：{"qaIds":[1,2],"daysBefore":7}。daysBefore 表示补算最近 N 天创建（不含最近 1 小时）
 * 且还没有质量分的问答；qaIds 指定问答（同样只补没有质量分的）。不传参数默认 daysBefore=7。
 */
@Slf4j
@Service
public class UpdateQaQualityTask implements ScheduledTask {
    @Autowired
    private QuestionAnswerMapper qaMapper;
    @Autowired
    private UpdateQaQualityListener updateQaQualityListener;

    @Override
    public String description() {
        return "兜底补算问答质量分，参数 {\"qaIds\":[...],\"daysBefore\":7}";
    }

    @Override
    public void execute(String[] args) {
        log.info("===============UpdateQaQualityTask STARTS==================");
        UpdateQaQualityRequest request = args.length > 0 && !args[0].isBlank()
                ? JsonUtils.fromJson(args[0], UpdateQaQualityRequest.class) : new UpdateQaQualityRequest();
        if (request.getDaysBefore() == null && (request.getQaIds() == null || request.getQaIds().isEmpty())) {
            request.setDaysBefore(7);
        }
        List<Long> updateQualityQaIds = Lists.newArrayList();
        if (request.getDaysBefore() != null) {
            LocalDateTime startCreateTime = LocalDateTime.now().minusDays(request.getDaysBefore());
            LocalDateTime endCreateTime = LocalDateTime.now().minusHours(1);
            List<QuestionAnswer> qas = qaMapper.selectList(new LambdaQueryWrapper<QuestionAnswer>()
                    .gt(QuestionAnswer::getCreatedAt, startCreateTime)
                    .lt(QuestionAnswer::getCreatedAt, endCreateTime));
            updateQualityQaIds.addAll(withoutQuality(qas));
        }
        if (request.getQaIds() != null && !request.getQaIds().isEmpty()) {
            updateQualityQaIds.addAll(withoutQuality(qaMapper.selectBatchIds(request.getQaIds())));
        }
        List<Long> ids = updateQualityQaIds.stream().distinct().collect(Collectors.toList());
        log.info("qa ids to update quality: {}", ids);
        int updated = updateQaQualityListener.updateQaQuality(UpdateQaQualityEvent.builder().qaIds(ids).build());
        log.info("===============UpdateQaQualityTask ENDS, updated: {}==================", updated);
    }

    private static List<Long> withoutQuality(List<QuestionAnswer> qas) {
        return qas.stream()
                .filter(x -> Optional.ofNullable(JsonUtils.fromJson(x.getAttachInfo(), QaAttachInfo.class))
                        .map(QaAttachInfo::getQuality)
                        .orElse(null) == null)
                .map(QuestionAnswer::getId)
                .collect(Collectors.toList());
    }

    @Data
    public static class UpdateQaQualityRequest {
        private List<Long> qaIds;
        private Integer daysBefore;
    }
}
