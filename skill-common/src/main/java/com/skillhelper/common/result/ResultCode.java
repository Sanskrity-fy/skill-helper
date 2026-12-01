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
    CONTACT_REQUIRED(1011, "手机号和邮箱至少填写一个"),

    /* ===== 101x：验证码（短信 / 邮箱）===== */
    /** 验证码错误、已过期，或输错次数超限被作废 —— 前端据此清空输入并允许重新获取 */
    VERIFY_CODE_ERROR(1012, "验证码错误或已过期，请重新获取"),
    /** 同一目标在冷却期内重复点「获取验证码」 */
    VERIFY_CODE_TOO_FREQUENT(1013, "验证码发送过于频繁，请稍后再试"),
    /** 邮件通道不可用（SMTP 未配置 / 投递失败） */
    VERIFY_SEND_FAILED(1014, "验证码发送失败，请稍后重试或联系管理员"),
    /** 日发送量触顶（单目标或单 IP） */
    VERIFY_DAILY_LIMIT(1015, "获取验证码次数已达今日上限，请明天再试"),
    /** 场景 / 通道参数不合法，或该通道在本地不可用 */
    VERIFY_PARAM_ERROR(1016, "验证码请求参数不正确"),

    /* ===== 15xx：AI / RAG 模块业务码 ===== */
    /**
     * 大模型或向量模型没配置好（密钥为空、地址写错、模型名不存在）。
     *
     * 与 FAIL 分开的意义：这是「配置问题」，不是「代码出错」。
     * 管理端看到 1501 就该去查 application-dev-secret.yml，
     * 而不是去翻服务端异常栈。
     */
    AI_NOT_READY(1501, "智能助手尚未配置可用的大模型，请联系管理员"),
    /** 模型服务调用失败（限流、欠费、上游故障、网络不通） */
    AI_CALL_FAILED(1502, "智能助手暂时不可用，请稍后再试"),
    /** 知识库还没有任何可用切片，检索无从谈起 */
    RAG_EMPTY(1503, "知识库为空，请先在管理端完成知识库向量化"),
    /** 用户提问被违规词规则拦截 */
    SENSITIVE_BLOCKED(1504, "提问包含违规内容，已拦截");

    private final Integer code;
    private final String msg;

    ResultCode(Integer code, String msg) {
        this.code = code;
        this.msg = msg;
    }
}