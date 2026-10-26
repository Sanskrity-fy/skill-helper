package com.skillhelper.order.client;

import com.skillhelper.common.contact.UserContactVo;
import com.skillhelper.common.result.Result;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-01-15 10:00
 * @project skill-helper
 * @fileName UserContactClient.java
 */
/**
 * 调用 skill-user 的内部接口，取买卖双方的地址做下单快照。
 *
 * 为什么下单要远程取地址，而不是让前端把地址文本一起提交：
 *   前端提交的地址等于「让客户端自己写订单证据」——改个请求体就能伪造收货地址。
 *   所以前端只提交 addressId，服务端按 (buyerUserId, addressId) 向 user 服务取权威数据，
 *   卖家地址则由服务端按 sellerUserId 取对方的默认地址，全程不接受客户端传入的文本。
 *
 * contextId 必须显式写：本模块下可能还有别的指向 skill-user 的客户端，
 * Feign 默认用 service name 当上下文 id，两个同 id 会在启动期撞
 * 「The bean 'skill-user.FeignClientSpecification' could not be registered」。
 *
 * url 开关与其它服务一致：空 = 走 Nacos 服务发现；填 http://127.0.0.1:8081 = 本地直连。
 */
@FeignClient(name = "skill-user", contextId = "orderUserContactClient",
        path = "/internal/contact", url = "${skillhelper.user-service-url:}")
public interface UserContactClient {

    /** 批量取默认地址 + 手机号：下单时一次补齐所有卖家的服务地址 */
    @GetMapping("/batch")
    Result<List<UserContactVo>> listContacts(@RequestParam("ids") List<Long> ids);

    /** 取指定用户的指定地址：买家在页面上选的那条收货地址 */
    @GetMapping("/address")
    Result<UserContactVo> getUserAddress(@RequestParam("userId") Long userId,
                                         @RequestParam("addressId") Long addressId);
}
