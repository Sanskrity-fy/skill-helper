package com.skillhelper.service.client;

import com.skillhelper.common.auth.AuthInfo;
import com.skillhelper.common.result.Result;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-10-21 09:56
 * @project skill-helper
 * @fileName UserAuthClient.java
 */
/**
 * 调用 skill-user 的内部接口查角色码/权限码。
 *
 * name = "skill-user" 是 Nacos 里的服务名（skill-user 的 spring.application.name），
 * 由 @EnableFeignClients（启动类已开）+ nacos discovery 做服务发现和负载均衡。
 *
 * url 占位符 skillhelper.user-service-url 是可选的调试开关：
 * - 不配 = 空串 = 走 Nacos 服务发现（正常部署形态）；
 * - 配成 http://127.0.0.1:8081 = 直连 user 服务，本地不想起 Nacos 时用。
 *
 * 注意：这里用的是 /internal/auth 而不是 /user/xxx —— /user/** 会被网关路由，
 * 内部接口应该走没有路由的前缀，避免被外部直接调用。
 *
 * 注意 contextId：本服务和 UserContactClient 都指向 skill-user，
 * 而 Feign 默认用 service name 当上下文 id，两个客户端同 id 会在启动期撞
 * 「The bean 'skill-user.FeignClientSpecification' could not be registered」。
 * 只要有一个服务下挂了两个客户端，就必须显式给它们不同的 contextId。
 */
@FeignClient(name = "skill-user", contextId = "userAuthClient",
        path = "/internal/auth", url = "${skillhelper.user-service-url:}")
public interface UserAuthClient {

    @GetMapping("/{userId}")
    Result<AuthInfo> getAuthInfo(@PathVariable("userId") Long userId);
}
