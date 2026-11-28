package com.rebuild.phoebe.domain.event;

import lombok.AllArgsConstructor;
import lombok.Data;

/** CPT 订单下线退款事件（对应原项目 CptOrderRefundEvent）。 */
@Data
@AllArgsConstructor
public class CptOrderRefundEvent {
    private Long accountId;
    private Long orderId;
}
