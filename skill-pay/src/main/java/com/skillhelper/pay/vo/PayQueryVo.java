package com.skillhelper.pay.vo;

import lombok.Data;

import java.math.BigDecimal;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName PayQueryVo.java
 */
/**
 * 支付结果查询出参。
 *
 * payStatus 是【我方】流水状态（0 待支付 / 1 成功 / 2 失败）；
 * tradeStatus 是【支付宝】的交易状态（WAIT_BUYER_PAY / TRADE_SUCCESS / TRADE_CLOSED / TRADE_FINISHED）。
 * 两个都返回，排查时不用去猜是谁说的状态。
 */
@Data
public class PayQueryVo {

    private String orderNo;

    private String outTradeNo;

    private String tradeNo;

    private Integer payStatus;

    private String payStatusDesc;

    private String tradeStatus;

    private BigDecimal payAmount;

    /** 是否已支付成功（前端据此决定显示"支付成功"还是"继续等待"） */
    private Boolean paid;
}
