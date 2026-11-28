package com.rebuild.phoebe.web.task.audit;

import com.rebuild.phoebe.domain.common.utils.JsonUtils;
import com.rebuild.phoebe.domain.enums.AuditMode;
import com.rebuild.phoebe.domain.service.audit.AuditResultNotifyService;
import com.rebuild.phoebe.web.task.ScheduledTask;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * 审核结果回写任务。默认处理增量审核结果；参数 PATROL 只处理巡审结果。
 * 失败的物料不标记完成，下次任务重试。
 */
@Slf4j
@Service
public class AuditNotifyTask implements ScheduledTask {
    @Autowired
    private AuditResultNotifyService auditResultNotifyService;

    @Override
    public String description() {
        return "审核结果回写：把审核系统产出的结果回写到物料（人审理由优先），参数 PATROL 只处理巡审";
    }

    @Override
    public void execute(String[] args) {
        log.info("start execute AuditNotifyTask; args : {}", (Object) args);
        AuditMode mode = args.length > 0 && "PATROL".equalsIgnoreCase(args[0]) ? AuditMode.PATROL : AuditMode.INCREMENT;
        AuditResultNotifyService.NotifySummary summary = auditResultNotifyService.notifyAll(mode);
        log.info("AuditNotifyTask finished, mode: {}, summary: {}", mode, JsonUtils.toJson(summary));
        if (summary.getFailed() > 0) {
            throw new IllegalStateException("审核结果回写失败 " + summary.getFailed() + " 个物料，已保留待重试");
        }
    }
}
