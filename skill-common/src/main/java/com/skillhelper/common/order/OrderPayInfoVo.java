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
 *
 * 【一单多卖家改造说明】
 *   原来这里有一个 sellerUserId 字段，订单不再持有单一卖家之后它就没有意义了
 *   （一个订单可能有 N 个卖家），所以换成 sellerCount 便于前端/支付页展示
 *   「本单含 N 个服务商」。支付侧只用 buyerUserId / payAmount / orderStatus，
 *   因此这次改动对支付宝链路没有任何行为变化。
 *
 * orderStatus 现在是枚举名字符串（如 PAY_FAIL），见 common 的 OrderStatusEnum。
 */
@Data
public class OrderPayInfoVo {

    private String orderNo;

    private Long buyerUserId;

    /** 本单涉及的服务商数量（多卖家下单时 > 1） */
    private Integer sellerCount;

    /** 应付金额 */
    private BigDecimal payAmount;

    /** 订单支付状态（枚举名）：WAIT_PAY / PAYING / PAID / PAY_FAIL / CLOSED / FINISHED */
    private String orderStatus;

    /** 订单标题，用作支付宝 subject */
    private String subject;
}
