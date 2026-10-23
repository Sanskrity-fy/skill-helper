package com.skillhelper.order.controller;

import com.skillhelper.common.mq.PayResultMessage;
import com.skillhelper.common.order.OrderPayInfoVo;
import com.skillhelper.common.result.Result;
import com.skillhelper.order.service.OrderService;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName InternalOrderController.java
 */
/**
 * 内部接口：给 skill-pay 用。
 *
 * 安全边界与其它 /internal 一致：网关没有这个前缀的路由，服务只监听 127.0.0.1。
 * 不加权限注解（调用方是服务、请求里没有用户身份），
 * 但「订单是不是这个买家的」的校验在 pay 服务里做（它拿得到登录身份）。
 */
@RestController
@RequestMapping("/internal/order")
public class InternalOrderController {

    @Resource
    private OrderService orderService;

    /** 支付前查订单金额/买家/状态 */
    @GetMapping("/{orderNo}")
    public Result<OrderPayInfoVo> getPayInfo(@PathVariable("orderNo") String orderNo) {
        return Result.success(orderService.getPayInfo(orderNo));
    }

    /** 发起支付时把订单标成「支付中」（待支付/支付失败 -> 支付中） */
    @PostMapping("/{orderNo}/paying")
    public Result<Void> markPaying(@PathVariable("orderNo") String orderNo) {
        orderService.markPaying(orderNo);
        return Result.success();
    }

    /**
     * 支付结果的同步兜底入口。
     *
     * 正常链路是 skill-pay 发 MQ，由 {@code PayResultListener} 消费；
     * 但本地没装 RabbitMQ 时 MQ 投递会失败 —— pay 服务在这种情况下会退化成直接调这个接口，
     * 保证「支付宝已经扣款、订单却永远停在支付中」这种最糟情况不会出现。
     * 两条链路走的是同一个幂等实现，重复调用无副作用。
     */
    @PostMapping("/pay-result")
    public Result<Void> onPayResult(@RequestBody PayResultMessage message) {
        orderService.onPayResult(message);
        return Result.success();
    }
}
