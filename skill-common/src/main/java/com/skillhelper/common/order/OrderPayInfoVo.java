package com.skillhelper.common.order;

import lombok.Data;

import java.math.BigDecimal;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName OrderPayInfoVo.java
 */
/**
 * 订单支付所需信息（跨服务 DTO）。
 *
 * 生产方：skill-order 的 /internal/order/{orderNo}
 * 消费方：skill-pay（要拿金额去调支付宝，还要校验「这个订单是不是当前登录用户的」）
 *
 * 金额以服务端订单为准，绝不接受前端传来的金额。
 */
@Data
public class OrderPayInfoVo {

    private String orderNo;

    private Long buyerUserId;

    private Long sellerUserId;

    /** 应付金额 */
    private BigDecimal payAmount;

    /** 订单状态，取值见 common 的 OrderStatusEnum（1待支付 2支付中 3已支付 4支付失败 5交易完成） */
    private Integer orderStatus;

    /** 订单标题，用作支付宝 subject */
    private String subject;
}
