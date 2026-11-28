package com.rebuild.phoebe.domain.validate.dto;

import com.rebuild.phoebe.domain.validate.base.ErrorCode;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 校验错误：错误码 + 提示文案（文案可在错误码默认文案后追加明细，例如冲突时段）。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class BizError {
    private int code;
    private String msg;

    public BizError(ErrorCode errorCode) {
        this(errorCode.getCode(), errorCode.getMsg());
    }

    public static BizError getBizError(ErrorCode errorCode, String msg) {
        return new BizError(errorCode.getCode(), msg == null ? errorCode.getMsg() : msg);
    }

    public static BizError getBizError(ErrorCode errorCode) {
        return new BizError(errorCode);
    }
}
