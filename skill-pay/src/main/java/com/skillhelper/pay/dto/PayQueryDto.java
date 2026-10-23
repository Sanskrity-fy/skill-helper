package com.skillhelper.pay.dto;

import lombok.Data;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName PayQueryDto.java
 */
/**
 * 查询支付结果入参（两个参数给一个即可）。
 *
 * 两种来源：
 * - 从前端支付结果页回来时，支付宝 redirect 的 URL 里带的是 out_trade_no；
 * - 在「我的订单」里点「查询支付结果」时，手上只有 orderNo。
 *
 * 之所以要主动查询：支付宝的异步通知需要公网可达的 notify_url，
 * 本地开发基本收不到；主动调 alipay.trade.query 是生产上常用的补偿手段。
 */
@Data
public class PayQueryDto {

    private String orderNo;

    private String outTradeNo;
}
