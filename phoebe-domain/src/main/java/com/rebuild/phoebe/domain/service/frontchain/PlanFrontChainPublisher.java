package com.rebuild.phoebe.domain.service.frontchain;

import com.rebuild.phoebe.domain.event.RefreshPlanFrontChainEvent;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Set;

/** 物料变更后发布“刷新计划前链”事件；监听器在事务提交后异步处理。 */
@Component
public class PlanFrontChainPublisher {
    @Autowired
    private ApplicationEventPublisher eventPublisher;

    public void publish(Long accountId, Long planId) {
        if (accountId == null || planId == null) {
            return;
        }
        eventPublisher.publishEvent(new RefreshPlanFrontChainEvent(Map.of(accountId, Set.of(planId))));
    }
}
