package com.skillhelper.pay.controller;

import com.skillhelper.common.result.Result;
import com.skillhelper.pay.dto.PayCreateDto;
import com.skillhelper.pay.service.AlipayPayService;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName MockPayController.java
 */
/**
 * 模拟支付通道。
 *
 * 【为什么要有它】
 *   任务书明确要求：「支付环节采用模拟支付，须在文档中明确说明未接入真实支付渠道」。
 *   而支付宝沙箱并不总是可用 —— 沙箱应用的密钥可能被原作者重置、
 *   沙箱买家账号拿不到（用别人公开 demo 的 appid 时密码是私有的）、
 *   或者单纯是沙箱服务在维护。这些情况下如果只有「真实支付」一条路，
 *   整个「下单 -> 支付 -> 履约 -> 评价」闭环就演示不下去了。
 *
 * 【它不是绕过校验的后门】
 *   本接口复用 AlipayPayService 里那一整套落库与状态流转：
 *     归属校验、状态校验（只有可支付状态才放行）、订单标 支付中、
 *     写 t_pay_record 支付流水（pay_type=2 标记为模拟）、
 *     流水置成功、投递支付结果（MQ / 同步降级）-> 订单变 PAID 且写 t_order_log。
 *   和支付宝链路的唯一区别是「跳过向支付宝下单 + 验签」这一步。
 *
 *   正因为共用同一套实现，将来接真实渠道时，下游（订单状态机、统计、评价资格）
 *   一行都不用改 —— 这也是把它放在 service 层而不是直接写 SQL 的原因。
 *
 * 鉴权：需要登录（网关 JWT），身份取自 token，只能支付自己的订单。
 * 路径带 /pay 前缀，网关已把 /pay/** 路由到本服务。
 */
@Slf4j
@RestController
@RequestMapping("/pay/mock")
public class MockPayController {

    @Resource
    private AlipayPayService alipayPayService;

    /**
     * 模拟支付：body = { orderNo }
     *
     * Postman: POST /pay/mock/pay
     *          Headers: Authorization: Bearer xxx
     *          Body: { "orderNo": "20261127030125332873" }
     *
     * 成功后订单立即变成「已支付」，可直接点「全部确认完成」进入履约/评价环节。
     */
    @PostMapping("/pay")
    public Result<Void> pay(@RequestBody @Valid PayCreateDto dto) {
        alipayPayService.mockPay(dto.getOrderNo());
        log.info("模拟支付接口调用成功: orderNo={}", dto.getOrderNo());
        return Result.success();
    }
}
