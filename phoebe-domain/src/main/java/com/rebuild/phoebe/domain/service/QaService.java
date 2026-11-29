package com.rebuild.phoebe.domain.service;

import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.domain.Sort;
import java.util.ArrayList;
import com.rebuild.phoebe.common.BizException;
import com.rebuild.phoebe.domain.common.utils.JsonUtils;
import com.rebuild.phoebe.common.Evidence;
import com.rebuild.phoebe.common.EvidenceLevel;
import com.rebuild.phoebe.domain.config.PhoebeRules;
import com.rebuild.phoebe.domain.dto.ExcelImportResult;
import com.rebuild.phoebe.domain.dto.QaRequest;
import com.rebuild.phoebe.domain.entity.AuditTask;
import com.rebuild.phoebe.domain.entity.Plan;
import com.rebuild.phoebe.domain.entity.QuestionAnswer;
import com.rebuild.phoebe.domain.service.cpt.CptQuestionLockService;
import com.rebuild.phoebe.domain.entity.Unit;
import com.rebuild.phoebe.domain.enums.AuditStatus;
import com.rebuild.phoebe.domain.enums.AuditTargetType;
import com.rebuild.phoebe.domain.enums.QaSource;
import com.rebuild.phoebe.domain.enums.RunStatus;
import com.rebuild.phoebe.domain.repository.QuestionAnswerRepository;
import com.rebuild.phoebe.domain.validate.QaCheckService;
import com.rebuild.phoebe.domain.validate.dto.CheckResult;
import com.rebuild.phoebe.domain.validate.dto.QaBizObject;
import com.rebuild.phoebe.domain.service.frontchain.PlanFrontChainPublisher;
import lombok.RequiredArgsConstructor;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import com.rebuild.phoebe.domain.event.UpdateQaQualityEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 问答：创建、编辑、启停、删除、Excel 批量上传、审核回写。
 * 问题与答案作为一个完整业务对象，任何一方修改都重新送审 [I]。
 */
@Service
@RequiredArgsConstructor
@lombok.extern.slf4j.Slf4j
public class QaService implements AuditTargetHandler {
    private final QuestionAnswerRepository repository;
    private final PhoebeRules rules;
    private final Guard guard;
    private final QaCheckService qaCheckService;
    private final AuditService auditService;
    private final OpLogService opLog;
    private final PlanFrontChainPublisher planFrontChainPublisher;
    private final com.rebuild.phoebe.domain.service.media.QaMediaSyncService qaMediaSyncService;
    private final ApplicationEventPublisher eventPublisher;
    private final com.rebuild.phoebe.domain.service.cpt.CptQuestionLockService cptLockService;
    private final com.rebuild.phoebe.domain.repository.UnitRepository unitRepository;

    public List<QuestionAnswer> list(Long unitId, AuditStatus auditStatus, String keyword) {
        guard.unit(unitId);
        Specification<QuestionAnswer> spec = (root, q, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            ps.add(cb.equal(root.get("unitId"), unitId));
            if (auditStatus != null) {
                ps.add(cb.equal(root.get("auditStatus"), auditStatus));
            }
            if (keyword != null && !keyword.isBlank()) {
                ps.add(cb.like(root.get("question"), "%" + keyword + "%"));
            }
            return cb.and(ps.toArray(new Predicate[0]));
        };
        return repository.findAll(spec, Sort.by(Sort.Direction.DESC, "id"));
    }

    /** 账户级问答列表（推广管理“知识问答”层级 tab），可按计划/单元过滤。 */
    public List<QuestionAnswer> listByAccount(Long accountId, Long planId, Long unitId, AuditStatus auditStatus, String keyword) {
        Specification<QuestionAnswer> spec = (root, q, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            ps.add(cb.equal(root.get("accountId"), accountId));
            if (planId != null) {
                ps.add(cb.equal(root.get("planId"), planId));
            }
            if (unitId != null) {
                ps.add(cb.equal(root.get("unitId"), unitId));
            }
            if (auditStatus != null) {
                ps.add(cb.equal(root.get("auditStatus"), auditStatus));
            }
            if (keyword != null && !keyword.isBlank()) {
                String like = "%" + keyword + "%";
                ps.add(cb.or(cb.like(root.get("question"), like), cb.like(root.get("answer"), like)));
            }
            return cb.and(ps.toArray(new Predicate[0]));
        };
        return repository.findAll(spec, Sort.by(Sort.Direction.DESC, "id"));
    }

    public QuestionAnswer get(Long id) {
        return guard.qa(id);
    }

    @Transactional
    public QuestionAnswer create(Long unitId, QaRequest req) {
        Unit unit = guard.unit(unitId);
        return doCreate(unit, req);
    }

    @Evidence(level = EvidenceLevel.PUBLIC, source = "B", note = "每个单元下最多有100条问答")
    private QuestionAnswer doCreate(Unit unit, QaRequest req) {
        // CPT 计划：订单未下线、问题数不超过上限，问题标题锁定订单投放时段
        Plan cptPlan = cptLockService.cptPlanOf(unit.getPlanId());
        if (cptPlan != null) {
            cptLockService.checkBeforeCreate(cptPlan, 1);
        }
        QaBizObject biz = qaCheckService.checkOrThrow(toBiz(unit, null, req));
        CptQuestionLockService.LockPlan lockPlan = cptPlan == null ? null
                : cptLockService.check(cptPlan, null, biz.getQuestion(), Boolean.TRUE.equals(req.getIgnoreConflict()));
        QuestionAnswer qa = insert(biz);
        if (cptPlan != null) {
            cptLockService.lock(cptPlan, qa, lockPlan);
        }
        return qa;
    }

    private QaBizObject toBiz(Unit unit, QuestionAnswer old, QaRequest req) {
        QaBizObject biz = new QaBizObject();
        biz.setId(old == null ? null : old.getId());
        biz.setAccountId(unit.getAccountId());
        biz.setPlanId(unit.getPlanId());
        biz.setUnitId(unit.getId());
        biz.setQuestion(req.getQuestion());
        biz.setAnswer(req.getAnswer());
        biz.setBid(req.getBid());
        biz.setSource(old != null ? old.getSource() : (req.getSource() == null ? QaSource.MANUAL : req.getSource()));
        biz.setOldQuestion(old == null ? null : old.getQuestion());
        return biz;
    }

    private QuestionAnswer insert(QaBizObject biz) {
        return insert(biz, null);
    }

    private QuestionAnswer insert(QaBizObject biz, String attachInfo) {
        QuestionAnswer qa = new QuestionAnswer();
        qa.setAttachInfo(attachInfo);
        qa.setAccountId(biz.getAccountId());
        qa.setPlanId(biz.getPlanId());
        qa.setUnitId(biz.getUnitId());
        qa.setQuestion(biz.getQuestion());
        qa.setAnswer(biz.getAnswer());
        qa.setBid(biz.getBid());
        qa.setSource(biz.getSource());
        qa.setAuditStatus(AuditStatus.PENDING);
        qa.setStatus(RunStatus.ACTIVE);
        qa.setAuditVersion(1);
        qa = repository.save(qa);
        submitAudit(qa);
        opLog.log(qa.getAccountId(), "QA", qa.getId(), "CREATE", qa.getQuestion());
        planFrontChainPublisher.publish(qa.getAccountId(), qa.getPlanId());
        return repository.findById(qa.getId()).orElse(null);
    }

    @Transactional
    public QuestionAnswer update(Long id, QaRequest req) {
        QuestionAnswer qa = guard.qa(id);
        Unit unit = guard.unit(qa.getUnitId());
        QaBizObject biz = toBiz(unit, qa, req);
        boolean contentChanged = !Objects.equals(req.getQuestion(), qa.getQuestion()) || !Objects.equals(req.getAnswer(), qa.getAnswer());
        if (!contentChanged) {
            // 只改出价：不重新校验文本，只校验出价
            biz.setQuestion(null);
            biz.setAnswer(null);
        }
        biz = qaCheckService.checkOrThrow(biz);
        if (contentChanged) {
            contentChanged = !Objects.equals(biz.getQuestion(), qa.getQuestion()) || !Objects.equals(biz.getAnswer(), qa.getAnswer());
        }
        // CPT 问题改标题：重新检查并锁定时段（订单时段 + 补量时段，去掉已过去的日期）
        Plan cptPlan = contentChanged && !Objects.equals(biz.getQuestion(), qa.getQuestion())
                ? cptLockService.cptPlanOf(qa.getPlanId()) : null;
        CptQuestionLockService.LockPlan lockPlan = cptPlan == null ? null
                : cptLockService.check(cptPlan, qa.getId(), biz.getQuestion(), Boolean.TRUE.equals(req.getIgnoreConflict()));
        qa.setBid(req.getBid());
        if (contentChanged) {
            qa.setQuestion(biz.getQuestion());
            qa.setAnswer(biz.getAnswer());
            qa.setAuditVersion(qa.getAuditVersion() + 1);
            // [U] 原产品修改已通过问答后旧版是否继续展现未知；此处下线待审
            qa.setAuditStatus(AuditStatus.PENDING);
            qa.setRejectReason(null);
        }
        qa = repository.save(qa);
        if (lockPlan != null) {
            cptLockService.lock(cptPlan, qa, lockPlan);
        }
        if (contentChanged) {
            submitAudit(qa);
        }
        opLog.log(qa.getAccountId(), "QA", id, contentChanged ? "UPDATE_CONTENT" : "UPDATE_BID", req);
        planFrontChainPublisher.publish(qa.getAccountId(), qa.getPlanId());
        return repository.findById(id).orElse(null);
    }

    @Transactional
    public QuestionAnswer setStatus(Long id, RunStatus status) {
        QuestionAnswer qa = guard.qa(id);
        qa.setStatus(status);
        qa = repository.save(qa);
        opLog.log(qa.getAccountId(), "QA", id, status == RunStatus.ACTIVE ? "ENABLE" : "PAUSE", null);
        planFrontChainPublisher.publish(qa.getAccountId(), qa.getPlanId());
        return qa;
    }

    @Transactional
    public void delete(Long id) {
        QuestionAnswer qa = guard.qa(id);
        repository.delete(qa);
        opLog.log(qa.getAccountId(), "QA", id, "DELETE", qa.getQuestion());
        qaMediaSyncService.syncDeleted(qa);
        // 释放 CPT 问题锁定的时段
        cptLockService.release(id);
        planFrontChainPublisher.publish(qa.getAccountId(), qa.getPlanId());
    }

    private void submitAudit(QuestionAnswer qa) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("question", qa.getQuestion());
        snapshot.put("answer", qa.getAnswer());
        auditService.submit(qa.getAccountId(), AuditTargetType.QA, qa.getId(), qa.getAuditVersion(), qa.getQuestion(), snapshot, List.of());
    }

    // ------------------------------------------------------------------ 复制 / 转移

    /**
     * 复制问答到另一个计划（对应原项目 copyIdea）：
     * <ul>
     *   <li>[C] 复制到目标计划下的第一个单元；问题、答案、出价沿用原问答，记录复制来源 copyFromQaId</li>
     *   <li>[C] 过滤掉目标单元里已经复制过的问答（来源未删除时）</li>
     *   <li>[C] 整批走问答过滤链，部分成功也复制；目标是 CPT 计划时锁定订单时段，不忽略冲突</li>
     *   <li>[C] move=true 为转移（moveCptIdea）：复制时来源问题锁定的时段不算冲突，复制成功的来源问答随后删除</li>
     *   <li>[I] 复制出的问答重新送审（原项目沿用原审核状态的细节未见）</li>
     * </ul>
     *
     * @param qaIds 要复制的问答；为空则复制来源计划下全部问答
     */
    @Transactional
    public com.rebuild.phoebe.domain.dto.QaCopyResult copyQas(Long targetPlanId, Long sourcePlanId, List<Long> qaIds, boolean move) {
        return copyQas(targetPlanId, sourcePlanId, qaIds, null, null, move);
    }

    /** 正在转移问答的目标计划（原项目 Redis 锁 ZSYX_IDEA_MOVE_PREFIX + 计划 id）。 */
    private static final java.util.Set<Long> MOVING_PLANS = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /**
     * @param auditStatuses 只复制这些审核状态的问答（原项目 ideaAuditStatus），为空不限
     * @param runStatuses   只复制这些启停状态的问答（原项目 ideaPauseStatus），为空不限
     */
    @Transactional
    public com.rebuild.phoebe.domain.dto.QaCopyResult copyQas(Long targetPlanId, Long sourcePlanId, List<Long> qaIds,
                                                              List<AuditStatus> auditStatuses, List<RunStatus> runStatuses, boolean move) {
        if (!move) {
            return doCopyQas(targetPlanId, sourcePlanId, qaIds, auditStatuses, runStatuses, false);
        }
        // 转移问答任务按目标计划加锁
        if (!MOVING_PLANS.add(targetPlanId)) {
            throw BizException.state("该计划正在转移问答，请稍后再试");
        }
        try {
            if (qaIds == null || qaIds.isEmpty()) {
                throw BizException.badRequest("问答不能为空");
            }
            return doCopyQas(targetPlanId, sourcePlanId, qaIds, auditStatuses, runStatuses, true);
        } catch (BizException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            log.error("move qas failed, targetPlanId: {}, sourcePlanId: {}", targetPlanId, sourcePlanId, ex);
            throw BizException.state("移动问答失败，请稍后再试");
        } finally {
            MOVING_PLANS.remove(targetPlanId);
        }
    }

    private com.rebuild.phoebe.domain.dto.QaCopyResult doCopyQas(Long targetPlanId, Long sourcePlanId, List<Long> qaIds,
                                                                 List<AuditStatus> auditStatuses, List<RunStatus> runStatuses, boolean move) {
        com.rebuild.phoebe.domain.entity.Plan target = guard.plan(targetPlanId);
        com.rebuild.phoebe.domain.entity.Plan source = guard.plan(sourcePlanId);
        if (!Objects.equals(target.getAccountId(), source.getAccountId())) {
            throw BizException.forbidden();
        }
        if (Objects.equals(targetPlanId, sourcePlanId)) {
            throw BizException.badRequest("目标计划不能与来源计划相同");
        }
        if (move && (target.getPlanType() != com.rebuild.phoebe.domain.enums.PlanType.CPT
                || source.getPlanType() != com.rebuild.phoebe.domain.enums.PlanType.CPT)) {
            throw BizException.badRequest("转移只支持 CPT 计划之间的问答");
        }
        // 复制到第一个单元；转移到最新的单元（原项目 getLatestUnitByPlanId）
        java.util.Comparator<Unit> byId = java.util.Comparator.comparing(Unit::getId);
        List<Unit> targetUnits = unitRepository.findByPlanId(targetPlanId);
        Unit toUnit = (move ? targetUnits.stream().max(byId) : targetUnits.stream().min(byId))
                .orElseThrow(() -> BizException.state("复制到的计划下，没有单元"));
        List<QuestionAnswer> fromQas = repository.findByPlanId(sourcePlanId).stream()
                .filter(q -> qaIds == null || qaIds.isEmpty() || qaIds.contains(q.getId()))
                .filter(q -> auditStatuses == null || auditStatuses.isEmpty() || auditStatuses.contains(q.getAuditStatus()))
                .filter(q -> runStatuses == null || runStatuses.isEmpty() || runStatuses.contains(q.getStatus()))
                .sorted(java.util.Comparator.comparing(QuestionAnswer::getId))
                .collect(java.util.stream.Collectors.toList());

        com.rebuild.phoebe.domain.dto.QaCopyResult result = new com.rebuild.phoebe.domain.dto.QaCopyResult();
        result.setUnitId(toUnit.getId());
        if (!move) {
            // 过滤掉目标计划里已经复制过的物料
            java.util.Set<Long> copiedIds = repository.findByPlanId(targetPlanId).stream()
                    .map(q -> JsonUtils.fromJson(q.getAttachInfo(), com.rebuild.phoebe.domain.dto.QaAttachInfo.class))
                    .filter(Objects::nonNull)
                    .map(com.rebuild.phoebe.domain.dto.QaAttachInfo::getCopyFromQaId)
                    .filter(Objects::nonNull)
                    .collect(java.util.stream.Collectors.toSet());
            int before = fromQas.size();
            fromQas.removeIf(q -> copiedIds.contains(q.getId()));
            result.setSkippedNumber(before - fromQas.size());
        }

        Map<Long, QaBizObject> bizObjects = new LinkedHashMap<>();
        Map<Long, QuestionAnswer> index2From = new LinkedHashMap<>();
        for (int i = 0; i < fromQas.size(); i++) {
            QuestionAnswer from = fromQas.get(i);
            QaRequest req = new QaRequest();
            req.setQuestion(from.getQuestion());
            req.setAnswer(from.getAnswer());
            req.setBid(from.getBid());
            req.setSource(from.getSource());
            bizObjects.put((long) i, toBiz(toUnit, null, req));
            index2From.put((long) i, from);
        }
        com.rebuild.phoebe.domain.entity.Plan cptPlan = cptLockService.cptPlanOf(targetPlanId);
        Map<Long, CheckResult<QaBizObject>> checked = bizObjects.isEmpty() ? Map.of()
                : qaCheckService.check(toUnit.getAccountId(), bizObjects);
        List<Long> movedFromIds = new ArrayList<>();
        for (Map.Entry<Long, CheckResult<QaBizObject>> e : checked.entrySet()) {
            QuestionAnswer from = index2From.get(e.getKey());
            CheckResult<QaBizObject> r = e.getValue();
            if (!r.isPassed()) {
                result.getFail().add(new com.rebuild.phoebe.domain.dto.QaCopyResult.Failed(from.getId(), from.getQuestion(), r.getError().getMsg()));
                continue;
            }
            try {
                CptQuestionLockService.LockPlan lockPlan = null;
                if (cptPlan != null) {
                    cptLockService.checkBeforeCreate(cptPlan, 1);
                    lockPlan = cptLockService.check(cptPlan, null, r.getData().getQuestion(), false, move ? from.getId() : null);
                }
                com.rebuild.phoebe.domain.dto.QaAttachInfo info = new com.rebuild.phoebe.domain.dto.QaAttachInfo();
                info.setCopyFromQaId(move ? null : from.getId());
                QuestionAnswer created = insert(r.getData(), move ? null : JsonUtils.toJson(info));
                if (lockPlan != null) {
                    cptLockService.lock(cptPlan, created, lockPlan);
                }
                result.getSuccessQaIds().put(from.getId(), created.getId());
                if (move) {
                    movedFromIds.add(from.getId());
                }
            } catch (BizException ex) {
                result.getFail().add(new com.rebuild.phoebe.domain.dto.QaCopyResult.Failed(from.getId(), from.getQuestion(), ex.getMessage()));
            }
        }
        // 转移：删除复制成功的来源问答
        for (Long fromId : movedFromIds) {
            QuestionAnswer from = repository.findById(fromId).orElse(null);
            if (from != null) {
                cptLockService.release(fromId);
                repository.delete(from);
                qaMediaSyncService.syncDeleted(from);
            }
        }
        result.setSuccessNumber(result.getSuccessQaIds().size());
        result.setFailNumber(result.getFail().size());
        opLog.log(target.getAccountId(), "QA", targetPlanId, move ? "MOVE" : "COPY",
                (move ? "从计划#" : "复制计划#") + sourcePlanId + " 的问答：成功 " + result.getSuccessNumber()
                        + "，失败 " + result.getFailNumber() + (move ? "" : "，已复制过跳过 " + result.getSkippedNumber()));
        planFrontChainPublisher.publish(target.getAccountId(), targetPlanId);
        if (move) {
            planFrontChainPublisher.publish(source.getAccountId(), sourcePlanId);
        }
        return result;
    }

    // ------------------------------------------------------------------ Excel

    /**
     * Excel 批量上传 [P:A,B]：第一列问题、第二列答案；一次最多 100 条，超出部分忽略；逐行校验并返回错误。
     * 首行若为“问题/答案”表头则跳过 [I]。
     */
    @Transactional
    public ExcelImportResult importExcel(Long unitId, InputStream in) {
        Unit unit = guard.unit(unitId);
        if (cptLockService.cptPlanOf(unit.getPlanId()) != null) {
            // [I] CPT 问题逐条锁定时段并受订单问题数限制，不走批量上传
            throw BizException.badRequest("CPT 计划不支持 Excel 批量上传，请逐条新建问题");
        }
        ExcelImportResult result = new ExcelImportResult();
        DataFormatter fmt = new DataFormatter();
        try (Workbook wb = WorkbookFactory.create(in)) {
            Sheet sheet = wb.getSheetAt(0);
            Map<Long, QaBizObject> bizObjects = new LinkedHashMap<>();
            int dataRows = 0;
            for (Row row : sheet) {
                String q = fmt.formatCellValue(row.getCell(0)).trim();
                String a = fmt.formatCellValue(row.getCell(1)).trim();
                if (q.isEmpty() && a.isEmpty()) {
                    continue;
                }
                if (row.getRowNum() == 0 && q.contains("问题")) {
                    continue;
                }
                dataRows++;
                if (dataRows > rules.getExcelMaxRows()) {
                    result.setIgnored(result.getIgnored() + 1);
                    continue;
                }
                QaRequest req = new QaRequest();
                req.setQuestion(q);
                req.setAnswer(a);
                req.setSource(QaSource.EXCEL);
                bizObjects.put((long) row.getRowNum() + 1, toBiz(unit, null, req));
            }
            result.setTotalRows(dataRows);
            // 整批走过滤链：数量、重复按整批判断（与原项目批量校验一致）
            Map<Long, CheckResult<QaBizObject>> checked = qaCheckService.check(unit.getAccountId(), bizObjects);
            for (Map.Entry<Long, CheckResult<QaBizObject>> e : checked.entrySet()) {
                CheckResult<QaBizObject> r = e.getValue();
                if (r.isPassed()) {
                    insert(r.getData());
                    result.setSuccess(result.getSuccess() + 1);
                } else {
                    result.getErrors().add(new ExcelImportResult.RowError(e.getKey().intValue(),
                            bizObjects.get(e.getKey()).getQuestion(), r.getError().getMsg()));
                }
            }
        } catch (IOException | RuntimeException e) {
            if (e instanceof BizException be) {
                throw be;
            }
            throw BizException.badRequest("无法解析 Excel 文件：" + e.getMessage());
        }
        opLog.log(unit.getAccountId(), "QA", unitId, "EXCEL_IMPORT",
                "成功 " + result.getSuccess() + "，失败 " + result.getErrors().size() + "，忽略 " + result.getIgnored());
        return result;
    }

    public byte[] excelTemplate() {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet s = wb.createSheet("问答");
            Row h = s.createRow(0);
            h.createCell(0).setCellValue("问题");
            h.createCell(1).setCellValue("答案");
            Row r = s.createRow(1);
            r.createCell(0).setCellValue("示例：眼霜应该怎么挑选？");
            r.createCell(1).setCellValue("示例答案：请填写不少于80个汉字的完整回答，问题与答案中不能出现连续标点，也不能包含违禁词。"
                    + "每个文件最多上传100条问答，超出部分会被忽略，上传后系统会逐行校验并返回失败原因。");
            s.setColumnWidth(0, 40 * 256);
            s.setColumnWidth(1, 100 * 256);
            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    // ------------------------------------------------------------------ audit

    @Override
    public AuditTargetType type() {
        return AuditTargetType.QA;
    }

    @Override
    public void onApproved(AuditTask task) {
        QuestionAnswer qa = repository.findById(task.getTargetId()).orElse(null);
        if (qa != null && Objects.equals(qa.getAuditVersion(), task.getTargetVersion())) {
            qa.setAuditStatus(AuditStatus.APPROVED);
            qa.setRejectReason(null);
            // 发布到知识媒体（宝宝知道），首次通过回填 qid
            qaMediaSyncService.syncApproved(qa);
            repository.save(qa);
            // 审核通过后异步计算质量分（事务提交后执行）
            eventPublisher.publishEvent(UpdateQaQualityEvent.builder().qaIds(List.of(qa.getId())).build());
        }
    }

    @Override
    public Long planIdOf(AuditTask task) {
        return repository.findById(task.getTargetId()).map(QuestionAnswer::getPlanId).orElse(null);
    }

    @Override
    public void onRejected(AuditTask task, String reason) {
        QuestionAnswer qa = repository.findById(task.getTargetId()).orElse(null);
        if (qa != null && Objects.equals(qa.getAuditVersion(), task.getTargetVersion())) {
            qa.setAuditStatus(AuditStatus.REJECTED);
            qa.setRejectReason(reason);
            repository.save(qa);
        }
    }
}
