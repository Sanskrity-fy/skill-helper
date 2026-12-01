package com.skillhelper.user.vo;

import lombok.Data;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName SendVerifyCodeVo.java
 */

/**
 * 发送验证码的结果。
 *
 * 为什么要把 cooldown / expire 一起返回：
 *   前端需要它们来驱动「60 秒后重发」倒计时和「验证码 5 分钟内有效」的提示文案。
 *   写死在前端会导致改了后端配置两边不一致 —— 用户会看到一个假的倒计时。
 */
@Data
public class SendVerifyCodeVo {

    /** 通道：phone / email */
    private String channel;

    /** 脱敏后的目标，用于「已发送至 138****8888」这类提示 */
    private String targetMasked;

    /** 多少秒后可以重新发送 */
    private Integer cooldownSeconds;

    /** 验证码有效期（秒） */
    private Integer expireSeconds;

    /**
     * 开发模式回显的验证码。
     *
     * 只有 skillhelper.verify-code.echo-code=true 时才有值，
     * 生产环境恒为 null（此时前端不该展示任何验证码相关提示）。
     */
    private String debugCode;

    /** 给用户看的提示语，避免前端各写一份文案 */
    private String notice;
}
