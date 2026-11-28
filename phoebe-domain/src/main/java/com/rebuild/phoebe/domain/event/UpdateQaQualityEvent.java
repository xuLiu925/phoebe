package com.rebuild.phoebe.domain.event;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** 更新问答质量分事件（问答审核通过后发布；兜底任务也直接调用监听器）。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateQaQualityEvent {
    private List<Long> qaIds;
}
