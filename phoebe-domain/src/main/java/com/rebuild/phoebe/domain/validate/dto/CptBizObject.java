package com.rebuild.phoebe.domain.validate.dto;

import lombok.Data;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * CPT 下单校验对象。
 * <p>
 * 输入：账户、包断词、期望投放日期、是否忽略部分冲突。
 * 输出：availableRanges —— 去掉冲突后真正可以购买的时段。
 * 部分冲突且 ignoreConflict=true 时，只购买可用时段（与原项目“忽略冲突并提交，修改可售时段”一致）。
 */
@Data
public class CptBizObject {
    private Long accountId;
    private Long qaId;
    private String keyword;
    /** 归一化后的词（小写、去标点空格）。 */
    private String keywordNorm;
    private LocalDate startDate;
    private LocalDate endDate;
    private boolean ignoreConflict;
    /** 编辑/补量时排除自身订单。 */
    private Long excludeOrderId;
    /** 修改 CPT 问题时排除该问题自己已锁定的排期。 */
    private Long excludeQaId;

    private List<CptDateRange> availableRanges = new ArrayList<>();
    /** 被忽略的冲突说明（下单后写入操作记录）。 */
    private List<String> ignoredConflicts = new ArrayList<>();

    public long availableDays() {
        return availableRanges.stream().mapToLong(CptDateRange::days).sum();
    }
}
