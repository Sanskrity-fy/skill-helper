package com.skillhelper.user.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName VerifyCodeProperties.java
 */

/**
 * 验证码策略配置（对应 yml 的 {@code skillhelper.verify-code.*}）。
 *
 * 这里把「策略」和「通道」拆成两份配置：
 *   本类只管「码怎么生成、存多久、能试几次、多久能重发」；
 *   真正「怎么发出去」由 {@code skillhelper.mail.*} 决定。
 *   好处是将来换短信服务商时不用动这里的任何一条限流规则。
 */
@Data
@ConfigurationProperties(prefix = "skillhelper.verify-code")
public class VerifyCodeProperties {

    /** 验证码位数。6 位是行业惯例：10^6 种组合，配合 5 次错误上限足够 */
    private Integer length = 6;

    /** 有效期（秒）。5 分钟足够用户切换 App 收信，又不至于长期可被撞库 */
    private Integer ttlSeconds = 300;

    /** 同一目标（同一手机号/邮箱、同一场景）两次发送的最小间隔（秒） */
    private Integer resendIntervalSeconds = 60;

    /** 同一个验证码允许输错的次数，超过即作废，必须重新获取 */
    private Integer maxAttempts = 5;

    /** 同一目标每天最多发几条（防止有人拿你的邮箱当靶子） */
    private Integer dailyLimitPerTarget = 10;

    /**
     * 同一 IP 每天最多发几条。
     *
     * 这是【防刷的主要手段】：本接口不需要登录，如果只限制「单目标 60 秒一次」，
     * 攻击者换着目标发（每次都换一个邮箱）就能无限发下去，把邮件通道打成发射器。
     * 按 IP 卡日上限后，一天最多烧掉 30 封，代价可控。
     */
    private Integer dailyLimitPerIp = 30;

    /**
     * 开发模式：把验证码回传给前端并打在日志里。
     *
     * 【默认 false，而且只能在本机的 application-dev-secret.yml 里开】
     * 一旦在生产环境为 true，等于任何人只要调一次发送接口就能拿到验证码，
     * 验证码就完全失去意义了。所以这个开关刻意不写进 application.yml 的明文默认值，
     * 而是让人显式、刻意地去本地敏感文件里打开它。
     *
     * 开启时的行为：接口返回体里多一个 debugCode 字段，前端以「开发模式」样式展示，
     * 让答辩演示时能完整走完「发码 → 收码 → 填码 → 通过」的流程。
     */
    private Boolean echoCode = Boolean.FALSE;

    /**
     * 固定验证码（仅 echoCode=true 时生效）。
     *
     * 用途：自动化测试 / 前端联调时不想每次去日志里翻码。
     * 非空时，所有场景所有通道的验证码都返回这个值。
     * 与 echoCode 双重把关，避免生产环境被误配成一个固定码。
     */
    private String fixedCode = "";
}
