package com.rebuild.phoebe.domain.validate.dto;

import lombok.Data;

/**
 * 单个业务对象的校验结果：data 为（可能已被预处理过的）业务对象，error 为空表示通过。
 */
@Data
public class CheckResult<T> {
    private T data;
    private BizError error;

    public boolean isPassed() {
        return error == null;
    }

    public static <T> CheckResult<T> of(T data) {
        CheckResult<T> r = new CheckResult<>();
        r.setData(data);
        return r;
    }
}
