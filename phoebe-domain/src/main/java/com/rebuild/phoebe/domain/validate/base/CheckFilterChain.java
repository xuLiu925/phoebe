package com.rebuild.phoebe.domain.validate.base;

import com.rebuild.phoebe.domain.validate.dto.CheckResult;
import com.google.common.collect.Lists;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 过滤链：按顺序执行过滤器。某个对象一旦出错，后续过滤器不再处理它（其他对象继续）。
 */
public class CheckFilterChain<T> {
    private final List<AbstractCheckFilter<T>> filters;

    @SafeVarargs
    public CheckFilterChain(AbstractCheckFilter<T>... filters) {
        this.filters = Lists.newArrayList(filters);
    }

    public CheckResult<T> check(Long userId, Long opUid, T model) {
        Map<Long, T> one = new LinkedHashMap<>();
        one.put(1L, model);
        return check(userId, opUid, one).get(1L);
    }

    public Map<Long, CheckResult<T>> check(Long userId, Long opUid, Map<Long, T> bizObjects) {
        Map<Long, CheckResult<T>> result = new LinkedHashMap<>();
        Map<Long, T> pending = new LinkedHashMap<>(bizObjects);
        for (AbstractCheckFilter<T> filter : filters) {
            if (pending.isEmpty()) {
                break;
            }
            Map<Long, CheckResult<T>> partial = filter.check(userId, opUid, pending);
            for (Map.Entry<Long, CheckResult<T>> entry : partial.entrySet()) {
                CheckResult<T> r = entry.getValue();
                if (r == null) {
                    continue;
                }
                if (!r.isPassed()) {
                    result.put(entry.getKey(), r);
                    pending.remove(entry.getKey());
                } else if (r.getData() != null) {
                    pending.put(entry.getKey(), r.getData());
                }
            }
        }
        pending.forEach((k, v) -> result.put(k, CheckResult.of(v)));
        // 保持调用方的顺序
        Map<Long, CheckResult<T>> ordered = new LinkedHashMap<>();
        bizObjects.keySet().forEach(k -> ordered.put(k, result.get(k)));
        return ordered;
    }
}
