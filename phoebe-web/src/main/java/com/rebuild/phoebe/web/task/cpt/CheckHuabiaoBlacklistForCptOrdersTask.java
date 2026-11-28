package com.rebuild.phoebe.web.task.cpt;

import com.google.common.collect.ImmutableMap;
import com.google.common.collect.Lists;
import com.google.common.collect.Sets;
import com.rebuild.phoebe.domain.api.resource.ResourceFacade;
import com.rebuild.phoebe.domain.api.resource.WordConflictDto;
import com.rebuild.phoebe.domain.common.utils.MailUtils;
import com.rebuild.phoebe.domain.entity.Account;
import com.rebuild.phoebe.domain.entity.CptOrder;
import com.rebuild.phoebe.domain.enums.DecisionWordType;
import com.rebuild.phoebe.domain.enums.HitBlackListMode;
import com.rebuild.phoebe.domain.enums.WhiteListType;
import com.rebuild.phoebe.domain.repository.AccountRepository;
import com.rebuild.phoebe.domain.repository.CptOrderRepository;
import com.rebuild.phoebe.domain.service.hialert.HiAlertType;
import com.rebuild.phoebe.domain.service.hialert.PhoebeWarningAlertHelper;
import com.rebuild.phoebe.domain.service.question.QuestionCheckService;
import com.rebuild.phoebe.domain.service.whitelist.WhiteListService;
import com.rebuild.phoebe.domain.validate.base.ErrorCode;
import com.rebuild.phoebe.domain.validate.dto.CptDateRange;
import com.rebuild.phoebe.web.config.PhoebeFreeMarkerUtils;
import com.rebuild.phoebe.web.task.ScheduledTask;
import lombok.Builder;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * CPT 包词华表投放冲突巡检（每天跑一次）。
 * <p>
 * 对还没结束的有效 CPT 订单依次检查：
 * <ol>
 *   <li>账户是否被加入华表账户黑名单</li>
 *   <li>包断词是否命中华表关键词黑名单（先精确，再模糊）</li>
 *   <li>剩余投放日期是否与品专华表买词冲突</li>
 * </ol>
 * 前一步命中的订单不再参与后面的检查。冲突结果按账户分组发邮件给产品/运营，
 * 重点账户（CPT_NOTIFY_ACCOUNT_IDS 名单）额外抄送；邮件发送失败发告警。
 * 原项目按 userId % 32 分表逐表处理，重建版为单表。
 */
@Slf4j
@Component
public class CheckHuabiaoBlacklistForCptOrdersTask implements ScheduledTask {
    public static final String EMAIL_TITLE = "【知识营销】CPT包词华表投放冲突检查";
    private static final String FREEMARKER_DIR = "freemarker";

    @Autowired
    private CptOrderRepository cptOrderRepository;
    @Autowired
    private AccountRepository accountRepository;
    @Autowired
    private WhiteListService whiteListService;
    @Autowired
    private QuestionCheckService questionCheckService;
    @Autowired
    private ResourceFacade resourceFacade;
    @Autowired
    private MailUtils mailUtils;
    @Autowired
    private com.rebuild.phoebe.domain.repository.CptSalesOrderRepository cptSalesOrderRepository;
    @Autowired
    private com.rebuild.phoebe.domain.repository.CptAskOrderRepository cptAskOrderRepository;
    @Autowired
    private PhoebeWarningAlertHelper hiWarningAlert;
    @Value("${phoebe.task.cpt-conflict.mail-from:phoebe-noreply@example.com}")
    private String mailFrom;
    @Value("#{'${phoebe.task.cpt-conflict.pm-emails:pm@example.com}'.split(',')}")
    private List<String> pmEmailList = Lists.newArrayList();
    @Value("#{'${phoebe.task.cpt-conflict.extra-emails:}'.split(',')}")
    private List<String> extraEmailList = Lists.newArrayList();

    @Override
    public String description() {
        return "CPT 包词华表投放冲突巡检：账户黑名单 / 关键词黑名单 / 品专华表冲突，冲突结果发邮件";
    }

    @Override
    public void execute(String[] args) {
        LocalDate today = LocalDate.now();
        List<CptOrder> orders = cptOrderRepository.findByStatusAndEndDateGreaterThanEqual(CptOrder.ACTIVE, today);
        log.info("cpt orders: {}", orders.size());
        if (orders.isEmpty()) {
            return;
        }
        List<ConflictOrder> conflictOrders = checkConflicts(orders, today);
        log.info("conflict orders: {}", conflictOrders.size());
        sendEmail(conflictOrders);
    }

    public List<ConflictOrder> checkConflicts(List<CptOrder> orders, LocalDate today) {
        List<ConflictOrder> conflictOrders = Lists.newArrayList();

        // 过滤华表账户黑名单
        orders = filterHuabiaoBlockedAccounts(orders, conflictOrders);
        if (orders.isEmpty()) {
            return conflictOrders;
        }

        // 过滤命中华表关键词黑名单的
        orders = filterHuabiaoKeywordBlackList(orders, conflictOrders);
        if (orders.isEmpty()) {
            return conflictOrders;
        }

        filterHuabiaoPinzhuanConflicts(orders, conflictOrders, today);
        return conflictOrders;
    }

    private List<CptOrder> filterHuabiaoBlockedAccounts(List<CptOrder> orders, List<ConflictOrder> conflictOrders) {
        Set<String> blocked = Sets.newHashSet(whiteListService.getWhiteListValues(WhiteListType.HUABIAO_USER_ID_BLACKLIST));
        return orders.stream()
                .peek(o -> {
                    if (blocked.contains(String.valueOf(o.getAccountId()))) {
                        conflictOrders.add(toConflict(o, ErrorCode.CPT_QUESTION_HUABIAO_USER_ID_BLOCKED.getMsg()));
                    }
                })
                .filter(o -> !blocked.contains(String.valueOf(o.getAccountId())))
                .collect(Collectors.toList());
    }

    private List<CptOrder> filterHuabiaoKeywordBlackList(List<CptOrder> orders, List<ConflictOrder> conflictOrders) {
        List<String> keywords = orders.stream().map(CptOrder::getKeyword).distinct().collect(Collectors.toList());
        Set<String> blockKeywords = questionCheckService.checkQuestionHitKeywordBlackList(keywords,
                        DecisionWordType.HUABIAO, HitBlackListMode.EQUAL)
                .entrySet().stream().filter(Map.Entry::getValue).map(Map.Entry::getKey).collect(Collectors.toSet());
        keywords.removeAll(blockKeywords);
        Map<String, String> likeHits = keywords.isEmpty() ? Map.of()
                : questionCheckService.checkKeywordBlackList(keywords, DecisionWordType.HUABIAO_LIKE, HitBlackListMode.LIKE);
        orders.stream()
                .filter(o -> blockKeywords.contains(o.getKeyword()) || likeHits.containsKey(o.getKeyword()))
                .map(o -> toConflict(o, blockKeywords.contains(o.getKeyword())
                        ? ErrorCode.CPT_QUESTION_CONFLICT_HUABIAO_BLACK_LIST.getMsg()
                        : ErrorCode.CPT_QUESTION_CONFLICT_HUABIAO_BLACK_LIST_LIKE.getMsg() + "（" + likeHits.get(o.getKeyword()) + "）"))
                .forEach(conflictOrders::add);
        return orders.stream()
                .filter(o -> !blockKeywords.contains(o.getKeyword()) && !likeHits.containsKey(o.getKeyword()))
                .collect(Collectors.toList());
    }

    /** 是否与品专在华表的买词冲突（只检查今天及以后的日期）。 */
    private void filterHuabiaoPinzhuanConflicts(List<CptOrder> orders, List<ConflictOrder> conflictOrders, LocalDate today) {
        for (CptOrder o : orders) {
            LocalDate checkStart = o.getStartDate().isBefore(today) ? today : o.getStartDate();
            Map<String, WordConflictDto> conflictMap = resourceFacade.queryHuabiaoQueriesConflict(
                    List.of(o.getKeyword()), checkStart, o.getEndDate());
            WordConflictDto dto = conflictMap.get(o.getKeyword().trim().toLowerCase(Locale.ROOT));
            if (dto == null || !Boolean.TRUE.equals(dto.getIsConflict())) {
                continue;
            }
            List<CptDateRange> occupied = dto.getConflictIntervals().stream()
                    .map(i -> new CptDateRange(i.getStartDate(), i.getEndDate())).collect(Collectors.toList());
            String periods = CptDateRange.intersect(List.of(new CptDateRange(checkStart, o.getEndDate())), occupied)
                    .stream().map(CptDateRange::toDateRangeString).collect(Collectors.joining("<br>"));
            conflictOrders.add(toConflict(o, "与品专华表买词冲突，冲突时段：<br>" + periods));
        }
    }

    private void sendEmail(List<ConflictOrder> conflictOrders) {
        if (conflictOrders.isEmpty()) {
            return;
        }
        Map<Long, String> accountNames = accountRepository.findAllById(
                        conflictOrders.stream().map(ConflictOrder::getAccountId).distinct().collect(Collectors.toList()))
                .stream().collect(Collectors.toMap(Account::getId, Account::getCompanyName));
        Set<String> notifyAccountIds = Sets.newHashSet(whiteListService.getWhiteListValues(WhiteListType.CPT_NOTIFY_ACCOUNT_IDS));
        conflictOrders.stream()
                .peek(c -> c.setAccountName(accountNames.get(c.getAccountId())))
                .collect(Collectors.groupingBy(ConflictOrder::getAccountId))
                .forEach((accountId, list) -> sendEmail(list, notifyAccountIds.contains(String.valueOf(accountId))));
    }

    private void sendEmail(List<ConflictOrder> conflictOrders, boolean notifyExtra) {
        conflictOrders = conflictOrders.stream().sorted(Comparator.comparing(ConflictOrder::getOrderId))
                .collect(Collectors.toList());
        Map<String, Object> data = ImmutableMap.of("conflictOrders", conflictOrders);
        try {
            String emailContent = PhoebeFreeMarkerUtils.parseByClass(FREEMARKER_DIR, "cpt_conflict_orders_email.ftl", data);
            List<String> emailList = Lists.newArrayList(pmEmailList);
            if (notifyExtra) {
                emailList.addAll(extraEmailList);
            }
            // 询价单售卖的排期：抄送询价单上的销售邮箱
            emailList.addAll(salesEmails(conflictOrders));
            emailList.removeIf(e -> e == null || e.isBlank());
            log.info("email to {}, title: {}", emailList, EMAIL_TITLE);
            mailUtils.sendHtmlMail(mailFrom, emailList, EMAIL_TITLE, emailContent);
        } catch (Exception e) {
            log.error("send email failed", e);
            hiWarningAlert.asyncSendByType(HiAlertType.CPT_ORDER, "发送email邮件失败，email标题：" + EMAIL_TITLE);
        }
    }

    /** 冲突排期 → CPT 订单 → 询价单的销售邮箱。 */
    private List<String> salesEmails(List<ConflictOrder> conflictOrders) {
        List<Long> salesOrderIds = cptOrderRepository.findAllById(
                        conflictOrders.stream().map(ConflictOrder::getOrderId).distinct().collect(Collectors.toList()))
                .stream().map(CptOrder::getSalesOrderId).filter(java.util.Objects::nonNull).distinct()
                .collect(Collectors.toList());
        if (salesOrderIds.isEmpty()) {
            return Lists.newArrayList();
        }
        List<Long> askOrderIds = cptSalesOrderRepository.findAllById(salesOrderIds).stream()
                .map(com.rebuild.phoebe.domain.entity.CptSalesOrder::getAskOrderId).distinct().collect(Collectors.toList());
        return cptAskOrderRepository.findAllById(askOrderIds).stream()
                .map(com.rebuild.phoebe.domain.entity.CptAskOrder::getSalesEmail)
                .filter(e -> e != null && !e.isBlank()).distinct().collect(Collectors.toList());
    }

    private static ConflictOrder toConflict(CptOrder o, String reason) {
        return ConflictOrder.builder()
                .accountId(o.getAccountId())
                .orderId(o.getId())
                .keyword(o.getKeyword())
                .period(o.getStartDate() + "~" + o.getEndDate())
                .conflictReason(reason)
                .build();
    }

    @Data
    @Builder
    public static class ConflictOrder {
        private Long accountId;
        private String accountName;
        private Long orderId;
        private String keyword;
        private String period;
        private String conflictReason;
    }
}
