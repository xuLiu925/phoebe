package com.rebuild.phoebe.domain.event.listener;

import com.rebuild.phoebe.domain.common.utils.JsonUtils;
import com.rebuild.phoebe.domain.event.RefreshPlanFrontChainEvent;
import com.rebuild.phoebe.domain.service.frontchain.PlanFrontChainRefreshProcessor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 计划前链刷新监听：事务提交后异步执行（与原项目写法一致：AFTER_COMMIT + fallbackExecution + @Async）。
 */
@Slf4j
@Service
public class RefreshPlanFrontChainEventListener {
    private final PlanFrontChainRefreshProcessor processor;

    public RefreshPlanFrontChainEventListener(PlanFrontChainRefreshProcessor processor) {
        this.processor = processor;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Async
    public void refreshPlanFrontChain(RefreshPlanFrontChainEvent event) {
        log.info("listen to refresh plan front chain event: {}", JsonUtils.toJson(event));
        if (event.getUserIdToPlanIds() == null || event.getUserIdToPlanIds().isEmpty()) {
            return;
        }
        event.getUserIdToPlanIds().forEach((userId, planIds) -> {
            for (Long planId : planIds) {
                try {
                    processor.process(planId, userId);
                } catch (Exception e) {
                    log.error("refresh plan front chain failed, planId: {}", planId, e);
                }
            }
        });
        log.info("refresh plan front chain event finished");
    }
}
