package com.rebuild.phoebe.domain.service;

import jakarta.persistence.EntityManager;
import com.rebuild.phoebe.common.BizException;
import com.rebuild.phoebe.common.Evidence;
import com.rebuild.phoebe.common.EvidenceLevel;
import com.rebuild.phoebe.domain.config.PhoebeRules;
import com.rebuild.phoebe.domain.dto.AccountRequest;
import com.rebuild.phoebe.domain.entity.Account;
import com.rebuild.phoebe.domain.enums.AccountStatus;
import com.rebuild.phoebe.domain.repository.AccountRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

/** 广告账户。开通、余额等属于百度商业通用基础设施，此处为模拟 [I]。 */
@Service
@RequiredArgsConstructor
public class AccountService {
    private final AccountRepository repository;
    private final PhoebeRules rules;
    private final OpLogService opLog;
    private final EntityManager entityManager;

    public Account get(Long id) {
        Account a = repository.findById(id).orElse(null);
        if (a == null) {
            throw BizException.notFound("账户");
        }
        return a;
    }

    public List<Account> list() {
        return repository.findAllByOrderByIdAsc();
    }

    @Transactional
    @Evidence(level = EvidenceLevel.PUBLIC, source = "A,C", note = "医疗、成人用品、彩票行业暂无法开通")
    public Account create(AccountRequest req) {
        if (rules.getBannedIndustries().contains(req.getIndustry())) {
            throw BizException.badRequest("该行业暂不支持开通知识营销：" + req.getIndustry());
        }
        Account a = new Account();
        a.setName(req.getName());
        a.setCompanyName(req.getCompanyName());
        a.setWebsite(req.getWebsite());
        a.setConsultUrl(req.getConsultUrl());
        a.setIndustry(req.getIndustry());
        a.setBalance(req.getInitialBalance() == null ? BigDecimal.ZERO : req.getInitialBalance());
        a.setStatus(AccountStatus.ACTIVE);
        repository.save(a);
        opLog.log(a.getId(), "ACCOUNT", a.getId(), "CREATE", a);
        return a;
    }

    @Transactional
    public Account recharge(Long id, BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            throw BizException.badRequest("充值金额必须大于0");
        }
        get(id);
        addBalance(id, amount);
        opLog.log(id, "ACCOUNT", id, "RECHARGE", "模拟充值 " + amount);
        return get(id);
    }

    /** 退款（CPT 取消等）。 */
    @Transactional
    public void refund(Long id, BigDecimal amount, String reason) {
        if (amount == null || amount.signum() <= 0) {
            return;
        }
        addBalance(id, amount);
        opLog.log(id, "ACCOUNT", id, "REFUND", reason + " 退款 " + amount);
    }

    /** 预付扣款：余额不足直接报错，不允许扣成负数。 */
    @Transactional
    public void charge(Long id, BigDecimal amount, String reason) {
        Account a = get(id);
        if (a.getBalance().compareTo(amount) < 0) {
            throw new BizException(com.rebuild.phoebe.common.ErrorCode.INSUFFICIENT_FUNDS,
                    "账户余额不足：需要 " + amount + " 元，当前余额 " + a.getBalance() + " 元");
        }
        addBalance(id, amount.negate());
        opLog.log(id, "ACCOUNT", id, "CHARGE", reason + " 扣款 " + amount);
    }

    /** 扣费：最多扣到 0，返回实际扣费。 */
    @Transactional
    public BigDecimal deduct(Long id, BigDecimal amount) {
        Account a = get(id);
        BigDecimal actual = a.getBalance().min(amount).max(BigDecimal.ZERO);
        if (actual.signum() > 0) {
            addBalance(id, actual.negate());
        }
        return actual;
    }

    /**
     * 余额原子增减（UPDATE ... SET balance = balance + ?），随后刷新当前持久化上下文中的账户实体，
     * 保证同一事务内再读到的是最新余额。
     */
    private void addBalance(Long id, BigDecimal delta) {
        repository.addBalance(id, delta);
        repository.findById(id).ifPresent(entityManager::refresh);
    }
}
