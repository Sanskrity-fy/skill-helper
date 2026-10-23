package com.skillhelper.pay.client;

import com.skillhelper.common.mq.PayResultMessage;
import com.skillhelper.common.order.OrderPayInfoVo;
import com.skillhelper.common.result.Result;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName OrderPayClient.java
 */
/**
 * 调用 skill-order 的内部接口。
 *
 * 为什么支付服务要调订单：
 * 1. 金额必须以订单为准（前端传金额等于让人随便定价格）；
 * 2. 买家校验：订单的 buyerUserId 必须等于当前登录用户，否则等于替别人付款/查别人订单；
 * 3. 把订单标成「支付中」，让用户看到的状态和实际支付的进展一致。
 *
 * url 开关：空 = 走 Nacos；填 http://127.0.0.1:8083 = 本地直连。
 */
@FeignClient(name = "skill-order", path = "/internal/order", url = "${skillhelper.order-service-url:}")
public interface OrderPayClient {

    /** 订单支付信息（金额/买家/状态） */
    @GetMapping("/{orderNo}")
    Result<OrderPayInfoVo> getPayInfo(@PathVariable("orderNo") String orderNo);

    /** 待支付/支付失败 -> 支付中 */
    @PostMapping("/{orderNo}/paying")
    Result<Void> markPaying(@PathVariable("orderNo") String orderNo);

    /**
     * 支付结果同步兜底（MQ 不可用时才会走这里）。
     * 与 MQ 消费端是同一个幂等实现，重复调用无副作用。
     */
    @PostMapping("/pay-result")
    Result<Void> syncPayResult(@RequestBody PayResultMessage message);
}
