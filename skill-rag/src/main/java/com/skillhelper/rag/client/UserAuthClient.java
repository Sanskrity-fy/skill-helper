package com.skillhelper.rag.client;

import com.skillhelper.common.auth.AuthInfo;
import com.skillhelper.common.result.Result;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName UserAuthClient.java
 */

/**
 * 远程查询「某个用户拥有哪些角色码 / 权限码」。
 *
 * 为什么走 /internal/auth 而不是 /user/xxx：
 *   网关只路由 /user/、/service/、/order/、/rag/ 这几类前缀，/internal/** 没有任何路由，
 *   外部请求根本到不了；再加上目标服务只监听 127.0.0.1，等于双重收敛。
 *   如果把角色查询放到 /user 下面，等于把一个「查任意用户角色」的接口暴露给公网。
 *
 * 为什么用 contextId：
 *   同一个服务（skill-user）在多个模块里会有多个 Feign 客户端，
 *   不显式指定 contextId 会撞 Bean 名（Spring Cloud 会报 bean 定义冲突）。
 *
 * 为什么 url 用占位符：
 *   留空时走 Nacos 服务发现；本地不想起 Nacos 时把 skillhelper.user-service-url
 *   填成 http://127.0.0.1:8081 即可直连。这是本项目既有的联调开关。
 */
@FeignClient(name = "skill-user", contextId = "ragUserAuthClient",
        path = "/internal/auth", url = "${skillhelper.user-service-url:}")
public interface UserAuthClient {

    @GetMapping("/{userId}")
    Result<AuthInfo> getAuthInfo(@PathVariable("userId") Long userId);
}
