package com.skillhelper.user.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName MailProperties.java
 */

/**
 * 邮件发送配置（对应 yml 的 {@code skillhelper.mail.*}）。
 *
 * 【最重要的提醒】password 不是邮箱登录密码，而是「SMTP 授权码」：
 *   QQ 邮箱：设置 → 账户 → POP3/SMTP 服务 → 开启 → 生成授权码
 *   163 邮箱：设置 → POP3/SMTP/IMAP → 开启 → 新增授权密码
 *   用登录密码去连会直接报 535 认证失败，这是初次配置最常见的坑。
 *
 * 常见服务商的参数（直接照抄到 yml 即可）：
 *   QQ 邮箱    smtp.qq.com      465  ssl=true   starttls=false
 *   163 邮箱   smtp.163.com     465  ssl=true   starttls=false
 *   Gmail      smtp.gmail.com   587  ssl=false  starttls=true
 *   学校邮箱   看信息中心给的文档，多数也是 465 + SSL
 *
 * ready() 为 false 时整个邮箱通道不可用，此时：
 *   - 若 verify-code.echo-code 为 true（本地开发），降级成「验证码只打日志 + 回显页面」，
 *     保证不配 SMTP 也能把注册/找回密码流程走完；
 *   - 否则直接返回「邮件服务未配置」，不假装发送成功 ——
 *     让用户以为「验证码已发出」却永远收不到，比明确报错糟糕得多。
 */
@Data
@ConfigurationProperties(prefix = "skillhelper.mail")
public class MailProperties {

    /** 总开关。false 时邮箱通道降级（见类注释） */
    private Boolean enabled = Boolean.FALSE;

    /** SMTP 服务器地址 */
    private String host = "smtp.qq.com";

    /** 端口：465（SSL）/ 587（STARTTLS）/ 25（明文，几乎都禁用了） */
    private Integer port = 465;

    /** 登录账号，通常是完整邮箱地址 */
    private String username = "";

    /** SMTP 授权码（**不是**登录密码） */
    private String password = "";

    /** 发件人地址。留空则用 username，绝大多数服务商要求两者一致 */
    private String from = "";

    /** 发件人显示名（收件箱里显示的名字） */
    private String fromName = "技能接单交易平台";

    /** 465 端口用：直接 TLS 握手 */
    private Boolean sslEnabled = Boolean.TRUE;

    /** 587 端口用：明文连接后升级 TLS。与 sslEnabled 互斥，两个都开会被服务端拒绝 */
    private Boolean starttlsEnabled = Boolean.FALSE;

    /** 连接 / 读 / 写超时（毫秒）。给短一点：发信失败要快速失败，别让注册接口卡 30 秒 */
    private Integer timeoutMs = 10000;

    /** 配置是否完整可用 */
    public boolean ready() {
        return Boolean.TRUE.equals(enabled)
                && notBlank(host)
                && username != null && !username.isBlank()
                && password != null && !password.isBlank();
    }

    /** 实际使用的发件人地址 */
    public String effectiveFrom() {
        return from == null || from.isBlank() ? username : from;
    }

    private static boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }
}
