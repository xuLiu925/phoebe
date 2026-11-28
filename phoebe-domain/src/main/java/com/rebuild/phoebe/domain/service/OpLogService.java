package com.rebuild.phoebe.domain.service;

import com.rebuild.phoebe.domain.repository.Pages;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;
import java.util.ArrayList;
import java.util.List;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rebuild.phoebe.common.PageResult;
import com.rebuild.phoebe.common.UserContext;
import com.rebuild.phoebe.domain.entity.OperationLog;
import com.rebuild.phoebe.domain.repository.OperationLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;

/** 历史操作记录 [P:A]：默认最近一周，可筛选时间、下载。 */
@Service
@RequiredArgsConstructor
public class OpLogService {
    private final OperationLogRepository repository;
    private final ObjectMapper objectMapper;

    public void log(Long accountId, String targetType, Long targetId, String action, Object detail) {
        OperationLog log = new OperationLog();
        UserContext.CurrentUser u = UserContext.get();
        log.setAccountId(accountId);
        log.setUserId(u == null ? null : u.userId());
        log.setUsername(u == null ? "system" : u.username());
        log.setTargetType(targetType);
        log.setTargetId(targetId);
        log.setAction(action);
        log.setDetail(toJson(detail));
        repository.save(log);
    }

    public PageResult<OperationLog> page(Long accountId, LocalDate from, LocalDate to, String targetType, int pageNo, int size) {
        LocalDate f = from == null ? LocalDate.now().minusDays(6) : from;
        LocalDate t = to == null ? LocalDate.now() : to;
        Specification<OperationLog> spec = (root, q, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            if (accountId != null) {
                ps.add(cb.equal(root.get("accountId"), accountId));
            }
            if (targetType != null && !targetType.isBlank()) {
                ps.add(cb.equal(root.get("targetType"), targetType));
            }
            ps.add(cb.greaterThanOrEqualTo(root.get("createdAt"), f.atStartOfDay()));
            ps.add(cb.lessThan(root.get("createdAt"), t.plusDays(1).atStartOfDay()));
            return cb.and(ps.toArray(new Predicate[0]));
        };
        return Pages.result(repository.findAll(spec, Pages.idDesc(pageNo, size)));
    }

    private String toJson(Object o) {
        if (o == null) {
            return null;
        }
        if (o instanceof String s) {
            return s;
        }
        try {
            return objectMapper.writeValueAsString(o);
        } catch (JsonProcessingException e) {
            return String.valueOf(o);
        }
    }
}
