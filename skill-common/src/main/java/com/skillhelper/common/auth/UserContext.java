package com.skillhelper.common.auth;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName UserContext.java
 */
/**
 * 当前登录用户上下文（ThreadLocal）。
 *
 * 由 {@link AuthInterceptor#preHandle} 写入、{@link AuthInterceptor#afterCompletion} 清理。
 * 业务代码用 UserContext.getUserId() 取当前用户，而不是从请求参数里拿 userId ——
 * 后者等于让客户端自己声明身份。
 *
 * 只能在 Servlet 请求线程内使用；异步/子线程拿不到（需要显式传递）。
 */
public final class UserContext {

    private static final ThreadLocal<CurrentUser> HOLDER = new ThreadLocal<>();

    private UserContext() {
    }

    public static void set(Long userId, String username) {
        HOLDER.set(new CurrentUser(userId, username));
    }

    /** 未登录时返回 null */
    public static CurrentUser get() {
        return HOLDER.get();
    }

    /** 未登录时返回 null */
    public static Long getUserId() {
        CurrentUser user = HOLDER.get();
        return user == null ? null : user.userId();
    }

    public static String getUsername() {
        CurrentUser user = HOLDER.get();
        return user == null ? null : user.username();
    }

    /** 必须在请求结束时调用，否则线程池复用会造成身份串号与内存泄漏 */
    public static void clear() {
        HOLDER.remove();
    }

    public record CurrentUser(Long userId, String username) {
    }
}
