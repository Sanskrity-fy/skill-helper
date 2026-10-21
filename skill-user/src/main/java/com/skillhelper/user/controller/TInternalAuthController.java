package com.skillhelper.user.controller;

import com.skillhelper.common.auth.AuthInfo;
import com.skillhelper.common.result.Result;
import com.skillhelper.user.auth.DbPermissionProvider;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-10-21 09:52
 * @project skill-helper
 * @fileName TInternalAuthController.java
 */
/**
 * 内部接口：给其它微服务查某个用户的角色码 / 权限码。
 *
 * 为什么不让 skill-service 直接查 user_db：
 * 跨库直连等于把两个服务的数据耦合死，user 表结构一变，所有服务都要跟着改。
 * 走 HTTP 内部接口，user 模块是唯一的数据出口，其它服务只认这个 DTO。
 *
 * 路径为什么是 /internal 而不是 /user/internal：
 * 网关只路由 /user/**、/service/**、/order/**、/rag/**，/internal/** 没有任何路由，
 * 所以外部请求根本到不了这里；再加上服务只监听 127.0.0.1，只有同机服务能调。
 * 注意：不要把本类改到 /user 下面，那等于把这个「任意用户角色查询」接口暴露给公网。
 *
 * 不加 @RequiresPermission：调用方是服务（Feign），请求里没有用户身份，
 * 加了反而会被 AuthInterceptor 判成缺少身份(1006)。
 */
@RestController
@RequestMapping("/internal/auth")
public class TInternalAuthController {

    @Resource
    private DbPermissionProvider permissionProvider;

    /** 查用户的角色码 + 权限码（skill-service 的 RemotePermissionProvider 调用它） */
    @GetMapping("/{userId}")
    public Result<AuthInfo> getAuthInfo(@PathVariable("userId") Long userId) {
        AuthInfo authInfo = new AuthInfo();
        authInfo.setUserId(userId);
        authInfo.setRoleCodes(permissionProvider.getRoleCodes(userId));
        authInfo.setPermissionCodes(permissionProvider.getPermissionCodes(userId));
        return Result.success(authInfo);
    }
}
