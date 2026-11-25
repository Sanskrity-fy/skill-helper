package com.skillhelper.common.result;
import lombok.Getter;
/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-10-12 11:07
 * @project skill-helper
 * @fileName ResultCode.java
 */
/**
 * 业务状态码
 */
@Getter
public enum ResultCode {

    /** 成功 */
    SUCCESS(200, "操作成功"),
    /** 系统级失败：不再使用 500，避免与 HTTP 500 混淆 */
    FAIL(5001, "操作失败"),

    /* ===== 4xx：与 HTTP 语义对齐 ===== */
    PARAM_ERROR(400, "参数错误"),
    UNAUTHORIZED(401, "未登录或登录已过期"),
    FORBIDDEN(403, "无权限访问"),
    NOT_FOUND(404, "资源不存在"),

    /* ===== 1xxx：用户模块业务码 ===== */
    PHONE_REGISTERED(1001, "手机号已被注册"),
    USERNAME_EXISTS(1002, "账号已存在"),
    LOGIN_ERROR(1003, "账号或密码错误"),
    ACCOUNT_DISABLED(1004, "账户已被禁用"),
    USER_NOT_FOUND(1005, "用户不存在"),
    /**
     * 与 UNAUTHORIZED 区分开：本码专指「服务端没收到身份」，
     * 最常见原因是绕过网关直连了服务端口（X-User-Id 只有网关会注入）。
     * 排查时看到 1006 就该去查网关，而不是怀疑 token 过期。
     */
    IDENTITY_MISSING(1006, "缺少身份信息，请携带 token 并通过网关访问"),
    /** 数据库唯一键冲突，如手机号/账号重复（并发下的兜底，与 1001/1002 语义对应） */
    DUPLICATE_KEY(1007, "数据已存在，请勿重复提交"),
    /** 邮箱重复（t_user.uk_email 兜底） */
    EMAIL_REGISTERED(1008, "邮箱已被注册"),
    /** 图形验证码错误/过期/未填 —— 与 PARAM_ERROR 分开，前端据此自动刷新验证码 */
    CAPTCHA_ERROR(1009, "图形验证码错误或已过期"),
    /** 密码找回：重置凭证无效/过期/已使用 */
    RESET_TOKEN_INVALID(1010, "重置凭证无效或已过期，请重新获取"),
    /** 注册/绑定联系方式时，手机号和邮箱都为空 */
    CONTACT_REQUIRED(1011, "手机号和邮箱至少填写一个");

    private final Integer code;
    private final String msg;

    ResultCode(Integer code, String msg) {
        this.code = code;
        this.msg = msg;
    }
}