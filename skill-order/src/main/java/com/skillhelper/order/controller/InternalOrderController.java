package com.skillhelper.order.controller;

import com.skillhelper.common.comment.EvaluateCheckVo;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName InternalOrderController.java
 */
/**
 * 内部接口：给 skill-pay（支付）与 skill-service（评价资格）用。
 *
 * 安全边界与其它 /internal 一致：网关没有这个前缀的路由
 * （只转发 /user /order /pay /service /role /permission /rag），
 * 服务又只监听 127.0.0.1，外部进不来。
 * 不加权限注解（调用方是服务、请求里没有用户身份），
 * 但「订单是不是这个买家的」的校验在各调用方/本服务内部做。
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

    /**
     * 评价资格校验（skill-service 在提交评价前调用）。
     *
     * Postman: GET /internal/order/SO2026.../evaluate-check?buyerUserId=1&sellerUserId=2
     *
     * 返回 EvaluateCheckVo：
     *   - allowed=false 时 reason 直接给用户看（"服务尚未完成确认，请先确认收货后再评价"）；
     *   - allowed=true  时同时带出 skillId / subOrderNo / orderNo 等**权威快照**，
     *     skill-service 用它们落库，不采信前端请求体里的同名字段。
     *
     * 为什么用 GET：这是一个纯查询（不写库），语义上就该是幂等的 GET。
     * 不要因为"内部接口无所谓"就写成 POST —— 内部接口的语义一致性
     * 决定了以后能不能安全加缓存和重试。
     */
    @GetMapping("/{orderNo}/evaluate-check")
    public Result<EvaluateCheckVo> evaluateCheck(@PathVariable("orderNo") String orderNo,
                                                 @RequestParam("buyerUserId") Long buyerUserId,
                                                 @RequestParam("sellerUserId") Long sellerUserId) {
        return Result.success(orderService.evaluateCheck(orderNo, buyerUserId, sellerUserId));
    }
}
