package com.skillhelper.common.mq;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName PayResultMessage.java
 */
/**
 * 支付结果消息（skill-pay 生产 → skill-order 消费）。
 *
 * 为什么用 MQ 而不是让 pay 直接改订单状态：
 * 1. pay 不该写 order_db（跨库耦合），订单状态只有订单服务能改；
 * 2. 支付宝异步通知可能重复投递，MQ + 消费端幂等（条件 UPDATE）天然更安全；
 * 3. 通知处理要快速返回 "success" 给支付宝，落库和改订单状态解耦后不会互相拖慢。
 *
 * 消息体带 orderNo：消费端靠它定位订单，不依赖 outTradeNo 的格式。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PayResultMessage {

    /** 我方订单号（t_order.order_no） */
    private String orderNo;

    /** 我方支付流水号（t_pay_record.out_trade_no，一次支付尝试一个） */
    private String outTradeNo;

    /** 支付宝交易号 */
    private String tradeNo;

    /** 支付金额 */
    private BigDecimal payAmount;

    /**
     * 支付结果：1 成功 / 2 失败（与 t_pay_record.pay_status 对齐）
     */
    private Integer payStatus;

    /** 支付宝 trade_status，如 TRADE_SUCCESS / TRADE_CLOSED */
    private String tradeStatus;

    /** 原始报文/查询结果摘要，便于排查 */
    private String raw;
}
