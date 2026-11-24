package com.skillhelper.user.client;

import com.skillhelper.common.result.Result;
import com.skillhelper.common.stat.OrderStatVo;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName OrderStatClient.java
 */
/**
 * 调用 skill-order 的内部统计接口，拉取订单域聚合值。
 *
 * 【为什么不直连 order_db】
 *   方案 B 的整个前提就是「数据在谁那儿、谁负责算」。
 *   汇总服务一旦出现 order_db 的 SQL，「按业务拆库」就名存实亡：
 *   order_db 改字段、拆表、加分区都会连带卡住 skill-user 的发布。
 *   多一次 Feign 调用换来的是两侧可以独立演进，对毕设这种长期迭代的项目是划算的。
 *
 * contextId 必须显式写：本模块下还有别的指向 skill-order 的客户端时，
 * Feign 默认用服务名当上下文 id 会撞
 * 「The bean 'skill-order.FeignClientSpecification' could not be registered」。
 *
 * url 开关与其它服务一致：空 = 走 Nacos 服务发现；填 http://127.0.0.1:8083 = 本地直连。
 */
@FeignClient(name = "skill-order", contextId = "statOrderStatClient",
        path = "/internal/order/stat", url = "${skillhelper.order-service-url:}")
public interface OrderStatClient {

    /**
     * 某一天的订单域统计：列表首行是 ALL，其余每行一个类目。
     *
     * @param statDate yyyy-MM-dd
     */
    @GetMapping("/daily")
    Result<List<OrderStatVo>> daily(@RequestParam("statDate") String statDate);
}
