package com.rebuild.phoebe.domain.event;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;
import java.util.Set;

/** 刷新计划前链事件：账户 id → 计划 id 集合。 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class RefreshPlanFrontChainEvent {
    private Map<Long, Set<Long>> userIdToPlanIds;
}
