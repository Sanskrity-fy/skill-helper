package com.skillhelper.common.auth;

import com.skillhelper.common.exception.BizException;
import com.skillhelper.common.result.ResultCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Arrays;
import java.util.Set;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName AuthInterceptor.java
 */
/**
 * 认证 + 鉴权拦截器。
 *
 * 认证：从网关注入的 {@link AuthConstants#HEADER_USER_ID} 读取当前用户，写入 UserContext。
 * 鉴权：若目标方法（或所在类）标注了 {@link RequiresPermission}，校验用户权限。
 *
 * 设计取舍：
 * - 认证是「按需」的：只有标注了 @RequiresPermission 的接口才强制要求登录，
 *   否则 /user/login 这类公开接口会被拦住。
 * - 鉴权是「声明式」的：不标注就不校验，方便框架逐个接口灰度放开。
 *
 * 拦到的异常（BizException）会经 DispatcherServlet 交给 GlobalExceptionHandler 处理，
 * 因此返回的仍然是标准的 Result 信封，不会变成 500。
 */
@Slf4j
public class AuthInterceptor implements HandlerInterceptor {

    /** 允许为 null：该服务未提供 PermissionProvider 实现时只做认证不做鉴权 */
    private final PermissionProvider permissionProvider;

    public AuthInterceptor(PermissionProvider permissionProvider) {
        this.permissionProvider = permissionProvider;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        // 静态资源、错误转发等非 Controller 方法直接放行
        if (!(handler instanceof HandlerMethod handlerMethod)) {
            return true;
        }

        RequiresPermission required = resolveAnnotation(handlerMethod);
        Long userId = parseUserId(request);

        if (userId == null) {
            if (required != null) {
                // 接口要求权限却拿不到身份 => 服务端没收到身份（多半是绕过了网关）
                log.warn("受保护接口缺少身份信息: {} {}", request.getMethod(), request.getRequestURI());
                throw new BizException(ResultCode.IDENTITY_MISSING);
            }
            return true;
        }

        UserContext.set(userId, request.getHeader(AuthConstants.HEADER_USERNAME));

        if (required != null) {
            checkPermission(userId, required, request);
        }
        return true;
    }

    /** 方法上的注解优先，其次取类上的 */
    private RequiresPermission resolveAnnotation(HandlerMethod handlerMethod) {
        RequiresPermission annotation = handlerMethod.getMethodAnnotation(RequiresPermission.class);
        return annotation != null ? annotation : handlerMethod.getBeanType().getAnnotation(RequiresPermission.class);
    }

    private void checkPermission(Long userId, RequiresPermission required, HttpServletRequest request) {
        if (permissionProvider == null) {
            log.warn("接口 {} {} 标注了 @RequiresPermission，但当前服务未提供 PermissionProvider 实现，已跳过校验",
                    request.getMethod(), request.getRequestURI());
            return;
        }
        Set<String> owned = permissionProvider.getPermissionCodes(userId);
        if (owned == null) {
            owned = Set.of();
        }
        String[] need = required.value();
        boolean pass = required.requireAll()
                ? owned.containsAll(Arrays.asList(need))
                : Arrays.stream(need).anyMatch(owned::contains);
        if (!pass) {
            log.warn("权限不足: userId={}, 需要={}, 实际拥有={}", userId, Arrays.toString(need), owned);
            throw new BizException(ResultCode.FORBIDDEN);
        }
    }

    private Long parseUserId(HttpServletRequest request) {
        String raw = request.getHeader(AuthConstants.HEADER_USER_ID);
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return Long.valueOf(raw.trim());
        } catch (NumberFormatException e) {
            log.warn("非法的 {} 请求头: {}", AuthConstants.HEADER_USER_ID, raw);
            return null;
        }
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                Object handler, Exception ex) {
        // 必须清理：Tomcat 线程池会复用线程，不清理会导致身份串号
        UserContext.clear();
    }
}
