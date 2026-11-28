package com.rebuild.phoebe.domain.enums;

/**
 * CPT 询价单状态。
 * <ul>
 *   <li>ASKING：销售已录入，等待广告主确认付款</li>
 *   <li>ORDERED：广告主已确认，生成订单</li>
 *   <li>CANCELED：确认前作废</li>
 *   <li>REFUND：订单全部下线退款（对应原项目 AskPriceStatus.REFUND）</li>
 * </ul>
 */
public enum CptAskOrderStatus {
    ASKING, ORDERED, CANCELED, REFUND
}
