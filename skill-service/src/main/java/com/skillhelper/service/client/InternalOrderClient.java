package com.skillhelper.service.client;

import com.skillhelper.common.comment.EvaluateCheckVo;
import com.skillhelper.common.result.Result;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName InternalOrderClient.java
 */
/**
 * 调 skill-order 的内部接口，校验「这个订单现在能不能评价」。
 *
 * 【为什么评价资格必须问订单服务】
 * 评价表在 skill_db，订单在 order_db。判断「能不能评」需要的信息全在订单一侧：
 *   - 这个订单是不是当前用户的（buyer_user_id）
 *   - 这个服务商的子单是不是已经到了 FINISHED（买家确认收货）
 * 如果 skill-service 自己拼这些条件，就得直连 order_db（跨库，禁止），
 * 或者相信前端传来的「我已完成」标记（可以被伪造）。
 *
 * 所以让订单服务给结论，并且**顺手把 skillId / subOrderNo / orderNo 一起带回来** ——
 * 评价落库时用这些权威快照，而不是用请求体里的同名字段。
 *
 * contextId 必须显式写：同一个服务里所有指向 skill-order 的 Feign 客户端
 * 必须有不同的上下文 id，否则启动时会报 'skill-order.FeignClientSpecification'
 * 重复注册。
 *
 * url 留空走 Nacos 服务发现；本地不想起 Nacos 时填 http://127.0.0.1:8083。
 */
@FeignClient(name = "skill-order", contextId = "internalOrderClient",
        path = "/internal/order", url = "${skillhelper.order-service-url:}")
public interface InternalOrderClient {

    /**
     * 评价资格校验。
     *
     * @param orderNo      订单号
     * @param buyerUserId  发起评价的人（当前登录用户），订单服务会核对它是否等于买家
     * @param sellerUserId 想评价的服务商，订单服务会核对它在不在这个订单里
     * @return allowed=false 时 reason 直接给前端展示
     */
    @GetMapping("/{orderNo}/evaluate-check")
    Result<EvaluateCheckVo> checkEvaluate(@PathVariable("orderNo") String orderNo,
                                          @RequestParam("buyerUserId") Long buyerUserId,
                                          @RequestParam("sellerUserId") Long sellerUserId);
}
