package com.rebuild.phoebe.web.task.cpt;

import com.rebuild.phoebe.domain.service.cpt.CptSalesService;
import com.rebuild.phoebe.web.task.ScheduledTask;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/** 每天刷新 CPT 订单状态：等待上线 → 已上线 → 已下线（自然结束）。 */
@Slf4j
@Service
public class RefreshCptOrderStatusTask implements ScheduledTask {
    @Autowired
    private CptSalesService cptSalesService;

    @Override
    public String description() {
        return "刷新 CPT 订单状态：到投放日期上线，过结束日期下线";
    }

    @Override
    public void execute(String[] args) {
        int changed = cptSalesService.refreshStatus();
        log.info("cpt order status changed: {}", changed);
    }
}
