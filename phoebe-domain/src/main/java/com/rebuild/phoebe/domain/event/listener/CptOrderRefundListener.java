package com.rebuild.phoebe.domain.event.listener;

import com.rebuild.phoebe.domain.entity.Plan;
import com.rebuild.phoebe.domain.enums.RunStatus;
import com.rebuild.phoebe.domain.event.CptOrderRefundEvent;
import com.rebuild.phoebe.domain.repository.PlanRepository;
import com.rebuild.phoebe.domain.service.OpLogService;
import com.rebuild.phoebe.domain.service.frontchain.PlanFrontChainPublisher;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * CPT 订单下线后：暂停绑定的 CPT 计划并刷新前链 [I]。
 * 原项目该事件的处理方未见代码，这里按“订单下线即停止投放”实现。
 */
@Slf4j
@Component
public class CptOrderRefundListener {
    @Autowired
    private PlanRepository planRepository;
    @Autowired
    private PlanFrontChainPublisher planFrontChainPublisher;
    @Autowired
    private OpLogService opLog;

    @EventListener
    public void onRefund(CptOrderRefundEvent event) {
        log.info("cpt order refund, accountId: {}, orderId: {}", event.getAccountId(), event.getOrderId());
        for (Plan plan : planRepository.findByCptOrderId(event.getOrderId())) {
            if (plan.getStatus() != RunStatus.PAUSED) {
                plan.setStatus(RunStatus.PAUSED);
                planRepository.save(plan);
                opLog.log(plan.getAccountId(), "PLAN", plan.getId(), "PAUSE", "CPT 订单#" + event.getOrderId() + " 已下线");
            }
            planFrontChainPublisher.publish(plan.getAccountId(), plan.getId());
        }
    }
}
