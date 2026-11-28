package com.rebuild.phoebe.web.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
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
import com.rebuild.phoebe.domain.mapper.AlertMapper;
import com.rebuild.phoebe.domain.mapper.DecisionWordMapper;
import com.rebuild.phoebe.domain.mapper.HuabiaoOccupationMapper;
import com.rebuild.phoebe.domain.mapper.MailLogMapper;
import com.rebuild.phoebe.domain.mapper.TaskLogMapper;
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
    private TaskLogMapper taskLogMapper;
    @Autowired
    private AlertMapper alertMapper;
    @Autowired
    private MailLogMapper mailLogMapper;
    @Autowired
    private DecisionWordMapper decisionWordMapper;
    @Autowired
    private HuabiaoOccupationMapper huabiaoOccupationMapper;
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
        return Result.ok(taskLogMapper.selectPage(new Page<>(1, 50),
                new LambdaQueryWrapper<TaskLog>().orderByDesc(TaskLog::getId)).getRecords());
    }

    // ------------------------------------------------------------------ 告警 / 邮件

    @Operation(summary = "告警记录（最近 100 条）")
    @GetMapping("/alerts")
    public Result<List<Alert>> alerts() {
        return Result.ok(alertMapper.selectPage(new Page<>(1, 100),
                new LambdaQueryWrapper<Alert>().orderByDesc(Alert::getId)).getRecords());
    }

    @Operation(summary = "邮件发件箱（最近 50 封）")
    @GetMapping("/mails")
    public Result<List<MailLog>> mails() {
        return Result.ok(mailLogMapper.selectPage(new Page<>(1, 50),
                new LambdaQueryWrapper<MailLog>().orderByDesc(MailLog::getId)).getRecords());
    }

    // ------------------------------------------------------------------ 华表关键词黑名单

    @GetMapping("/decision-words")
    public Result<List<DecisionWord>> decisionWords() {
        return Result.ok(decisionWordMapper.selectList(new LambdaQueryWrapper<DecisionWord>().orderByAsc(DecisionWord::getId)));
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
        decisionWordMapper.insert(w);
        return Result.ok(w);
    }

    @DeleteMapping("/decision-words/{id}")
    public Result<Void> deleteDecisionWord(@PathVariable Long id) {
        decisionWordMapper.deleteById(id);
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
        return Result.ok(huabiaoOccupationMapper.selectList(
                new LambdaQueryWrapper<HuabiaoOccupation>().orderByAsc(HuabiaoOccupation::getStartDate)));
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
        huabiaoOccupationMapper.insert(o);
        return Result.ok(o);
    }

    @DeleteMapping("/huabiao-occupations/{id}")
    public Result<Void> deleteOccupation(@PathVariable Long id) {
        huabiaoOccupationMapper.deleteById(id);
        return Result.ok();
    }
}
