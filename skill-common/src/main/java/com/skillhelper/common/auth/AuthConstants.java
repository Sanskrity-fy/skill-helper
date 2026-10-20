package com.skillhelper.common.auth;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName AuthConstants.java
 */
/**
 * 认证相关的常量。
 *
 * 网关校验 JWT 通过后，把用户身份以请求头的形式透传给下游业务服务；
 * 业务服务再从请求头还原身份（见 {@link AuthInterceptor}）。
 */
public final class AuthConstants {

    /** 客户端携带 token 的请求头 */
    public static final String AUTH_HEADER = "Authorization";

    /** token 前缀 */
    public static final String BEARER_PREFIX = "Bearer ";

    /** 网关透传的用户ID（业务服务只信任这个头，且该头必须由网关覆盖写入） */
    public static final String HEADER_USER_ID = "X-User-Id";

    /** 网关透传的用户名 */
    public static final String HEADER_USERNAME = "X-User-Name";

    private AuthConstants() {
    }
}
