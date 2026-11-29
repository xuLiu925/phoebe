package com.rebuild.phoebe.web.controller;

import com.rebuild.phoebe.domain.repository.Pages;
import com.rebuild.phoebe.common.BizException;
import com.rebuild.phoebe.common.Result;
import com.rebuild.phoebe.domain.entity.Alert;
import com.rebuild.phoebe.domain.entity.DecisionWord;
import com.rebuild.phoebe.domain.entity.HuabiaoOccupation;
import com.rebuild.phoebe.domain.entity.MailLog;
import com.rebuild.phoebe.domain.entity.TaskLog;
import com.rebuild.phoebe.domain.entity.WhiteListItem;
import com.rebuild.phoebe.domain.enums.DecisionWordType;
import com.rebuild.phoebe.domain.enums.WhiteListType;
import com.rebuild.phoebe.domain.repository.AlertRepository;
import com.rebuild.phoebe.domain.repository.DecisionWordRepository;
import com.rebuild.phoebe.domain.repository.HuabiaoOccupationRepository;
import com.rebuild.phoebe.domain.repository.MailLogRepository;
import com.rebuild.phoebe.domain.repository.TaskLogRepository;
import com.rebuild.phoebe.domain.service.whitelist.WhiteListService;
import com.rebuild.phoebe.web.task.TaskRunService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 运营后台：定时任务、告警、邮件发件箱、华表黑名单 / 名单 / 华表已售排期维护（仅 ADMIN）。
 */
@Tag(name = "运营后台：任务 / 告警 / 名单")
@RestController
@RequestMapping("/api/admin")
public class AdminOpsController {
    @Autowired
    private TaskRunService taskRunService;
    @Autowired
    private TaskLogRepository taskLogRepository;
    @Autowired
    private AlertRepository alertRepository;
    @Autowired
    private MailLogRepository mailLogRepository;
    @Autowired
    private DecisionWordRepository decisionWordRepository;
    @Autowired
    private HuabiaoOccupationRepository huabiaoOccupationRepository;
    @Autowired
    private WhiteListService whiteListService;

    // ------------------------------------------------------------------ 定时任务

    @Operation(summary = "定时任务列表（任务名 → 说明）")
    @GetMapping("/tasks")
    public Result<Map<String, String>> tasks() {
        return Result.ok(taskRunService.listTasks());
    }

    public record RunTaskRequest(List<String> args) {
    }

    @Operation(summary = "手动执行定时任务（与 crontab 以 task 模式执行效果相同）")
    @PostMapping("/tasks/{name}/run")
    public Result<TaskLog> runTask(@PathVariable String name, @RequestBody(required = false) RunTaskRequest req) {
        String[] args = req == null || req.args() == null ? new String[0] : req.args().toArray(new String[0]);
        return Result.ok(taskRunService.run(name, args));
    }

    @Operation(summary = "定时任务执行记录（最近 50 条）")
    @GetMapping("/tasks/logs")
    public Result<List<TaskLog>> taskLogs() {
        return Result.ok(taskLogRepository.findAll(Pages.idDesc(1, 50)).getContent());
    }

    // ------------------------------------------------------------------ 告警 / 邮件

    @Operation(summary = "告警记录（最近 100 条）")
    @GetMapping("/alerts")
    public Result<List<Alert>> alerts() {
        return Result.ok(alertRepository.findAll(Pages.idDesc(1, 100)).getContent());
    }

    @Operation(summary = "邮件发件箱（最近 50 封）")
    @GetMapping("/mails")
    public Result<List<MailLog>> mails() {
        return Result.ok(mailLogRepository.findAll(Pages.idDesc(1, 50)).getContent());
    }

    @Autowired
    private com.rebuild.phoebe.domain.repository.EventTrackRepository eventTrackRepository;

    @Operation(summary = "埋点事件（最近 100 条）")
    @GetMapping("/event-tracks")
    public Result<List<com.rebuild.phoebe.domain.entity.EventTrack>> eventTracks() {
        return Result.ok(eventTrackRepository.findTop100ByOrderByIdDesc());
    }

    @Autowired
    private com.rebuild.phoebe.domain.service.cpt.CptPromotionService cptPromotionService;

    @Operation(summary = "CPT 限时优惠列表")
    @GetMapping("/cpt-promotions")
    public Result<List<com.rebuild.phoebe.domain.entity.CptPromotion>> cptPromotions() {
        return Result.ok(cptPromotionService.listAll());
    }

    @Operation(summary = "新建 CPT 限时优惠：discount 为 {\"type\":\"RATE\",\"value\":0.9} 或 {\"type\":\"MINUS\",\"value\":200}")
    @PostMapping("/cpt-promotions")
    public Result<com.rebuild.phoebe.domain.entity.CptPromotion> createCptPromotion(
            @RequestBody com.rebuild.phoebe.domain.service.cpt.CptPromotionService.PromotionRequest req) {
        return Result.ok(cptPromotionService.create(req));
    }

    @Operation(summary = "开关 CPT 限时优惠")
    @PostMapping("/cpt-promotions/{id}/status")
    public Result<com.rebuild.phoebe.domain.entity.CptPromotion> setCptPromotionStatus(
            @PathVariable Long id, @RequestParam boolean status) {
        return Result.ok(cptPromotionService.setStatus(id, status));
    }

    // ------------------------------------------------------------------ 华表关键词黑名单

    @GetMapping("/decision-words")
    public Result<List<DecisionWord>> decisionWords() {
        return Result.ok(decisionWordRepository.findAllByOrderByIdAsc());
    }

    public record DecisionWordRequest(String word, DecisionWordType type, String remark) {
    }

    @PostMapping("/decision-words")
    public Result<DecisionWord> addDecisionWord(@RequestBody DecisionWordRequest req) {
        if (StringUtils.isBlank(req.word()) || req.type() == null) {
            throw BizException.badRequest("请填写词和类型");
        }
        DecisionWord w = new DecisionWord();
        w.setWord(req.word().trim());
        w.setType(req.type());
        w.setRemark(req.remark());
        decisionWordRepository.save(w);
        return Result.ok(w);
    }

    @DeleteMapping("/decision-words/{id}")
    public Result<Void> deleteDecisionWord(@PathVariable Long id) {
        decisionWordRepository.deleteById(id);
        return Result.ok();
    }

    // ------------------------------------------------------------------ 名单

    @GetMapping("/white-list")
    public Result<List<WhiteListItem>> whiteList(@RequestParam(required = false) WhiteListType type) {
        return Result.ok(whiteListService.getWhiteList(type));
    }

    public record WhiteListRequest(WhiteListType type, String value, String remark) {
    }

    @PostMapping("/white-list")
    public Result<WhiteListItem> addWhiteList(@RequestBody WhiteListRequest req) {
        if (StringUtils.isBlank(req.value()) || req.type() == null) {
            throw BizException.badRequest("请填写名单类型和值");
        }
        return Result.ok(whiteListService.add(req.type(), req.value(), req.remark()));
    }

    @DeleteMapping("/white-list/{id}")
    public Result<Void> deleteWhiteList(@PathVariable Long id) {
        whiteListService.remove(id);
        return Result.ok();
    }

    // ------------------------------------------------------------------ 华表已售排期（模拟外部资源系统）

    @GetMapping("/huabiao-occupations")
    public Result<List<HuabiaoOccupation>> occupations() {
        return Result.ok(huabiaoOccupationRepository.findAllByOrderByStartDateAsc());
    }

    public record OccupationRequest(String word,
                                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
                                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
                                    String source) {
    }

    @PostMapping("/huabiao-occupations")
    public Result<HuabiaoOccupation> addOccupation(@RequestBody OccupationRequest req) {
        if (StringUtils.isBlank(req.word()) || req.startDate() == null || req.endDate() == null
                || req.endDate().isBefore(req.startDate())) {
            throw BizException.badRequest("请填写词和正确的日期范围");
        }
        HuabiaoOccupation o = new HuabiaoOccupation();
        o.setWord(req.word().trim().toLowerCase(Locale.ROOT));
        o.setStartDate(req.startDate());
        o.setEndDate(req.endDate());
        o.setSource(StringUtils.defaultIfBlank(req.source(), "品专"));
        huabiaoOccupationRepository.save(o);
        return Result.ok(o);
    }

    @DeleteMapping("/huabiao-occupations/{id}")
    public Result<Void> deleteOccupation(@PathVariable Long id) {
        huabiaoOccupationRepository.deleteById(id);
        return Result.ok();
    }
}
