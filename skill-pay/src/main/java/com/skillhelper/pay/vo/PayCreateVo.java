package com.skillhelper.pay.vo;

import lombok.Data;

import java.math.BigDecimal;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName PayCreateVo.java
 */
/**
 * 发起支付的返回体。
 *
 * 同时给两种形态，前端按需取用：
 * - formHtml：POST 表单（pageExecute 默认方式），前端 write 到新窗口后自动提交；
 * - payUrl：GET 拼接好的完整跳转地址，直接 window.location 也行。
 *
 * 为什么给两种而不是只给一种：不同 SDK/浏览器下 GET 与 POST 的兼容性不一样，
 * 两个都在手上，出了问题不用改后端。
 */
@Data
public class PayCreateVo {

    private String orderNo;

    private String outTradeNo;

    /** 应付金额（以订单为准） */
    private BigDecimal payAmount;

    /** 支付宝 PC 网页支付表单（POST） */
    private String formHtml;

    /** 支付宝 PC 网页支付跳转链接（GET） */
    private String payUrl;

    private String subject;
}
