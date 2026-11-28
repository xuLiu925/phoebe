package com.rebuild.phoebe.domain.validate.base;

import com.rebuild.phoebe.domain.validate.dto.CheckResult;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 校验过滤器基类。
 * <p>
 * 对齐原项目的过滤链写法：
 * <ul>
 *   <li>单个对象校验 {@link #check(Long, Long, Object)}，userId 为广告主，opUid 为实际操作人（代登录时不同）</li>
 *   <li>批量校验 {@link #check(Long, Long, Map)}，key 为调用方给的序号（如 Excel 行号）；
 *       需要跨对象判断的过滤器（数量、重复）覆盖批量方法，单个方法委托给批量方法</li>
 *   <li>过滤器可以修改业务对象（预处理），结果中的 data 是处理后的对象</li>
 * </ul>
 */
public abstract class AbstractCheckFilter<T> {

    public CheckResult<T> check(Long userId, Long opUid, T model) {
        return CheckResult.of(model);
    }

    public Map<Long, CheckResult<T>> check(Long userId, Long opUid, Map<Long, T> bizObjects) {
        Map<Long, CheckResult<T>> result = new LinkedHashMap<>();
        for (Map.Entry<Long, T> entry : bizObjects.entrySet()) {
            result.put(entry.getKey(), check(userId, opUid, entry.getValue()));
        }
        return result;
    }
}
