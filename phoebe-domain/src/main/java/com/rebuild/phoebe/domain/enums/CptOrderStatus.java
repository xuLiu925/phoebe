package com.rebuild.phoebe.domain.enums;

/** CPT 订单状态（对应原项目 OrderStatus）：等待上线 / 已上线 / 已下线。 */
public enum CptOrderStatus {
    WAIT_ONLINE, ONLINE, OFFLINE;

    /** 等待上线和已上线的订单下线时都需要退款。 */
    public boolean needRefund() {
        return this == WAIT_ONLINE || this == ONLINE;
    }
}
