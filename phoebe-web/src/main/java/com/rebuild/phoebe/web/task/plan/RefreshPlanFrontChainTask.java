package com.rebuild.phoebe.web.task.plan;

import com.rebuild.phoebe.domain.entity.Plan;
import com.rebuild.phoebe.domain.repository.PlanRepository;
import com.rebuild.phoebe.domain.service.frontchain.PlanFrontChainRefreshProcessor;
import com.rebuild.phoebe.web.task.ScheduledTask;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;

/** 兜底全量刷新计划前链（事件丢失或数据修复后使用）。参数可选：计划 id。 */
@Slf4j
@Service
public class RefreshPlanFrontChainTask implements ScheduledTask {
    @Autowired
    private PlanRepository planRepository;
    @Autowired
    private PlanFrontChainRefreshProcessor processor;

    @Override
    public String description() {
        return "兜底刷新计划前链状态，参数可选：计划 id";
    }

    @Override
    public void execute(String[] args) {
        List<Plan> plans = args.length > 0 && !args[0].isBlank()
                ? planRepository.findAllById(List.of(Long.valueOf(args[0].trim())))
                : planRepository.findAll();
        log.info("refresh front chain for {} plans", plans.size());
        plans.forEach(p -> processor.process(p.getId(), p.getAccountId()));
    }
}
