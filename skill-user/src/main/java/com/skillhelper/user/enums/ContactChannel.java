package com.skillhelper.user.enums;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName ContactChannel.java
 */

/**
 * 验证码发送通道。
 *
 * 两个通道在实现上是非对称的，这点必须写清楚，否则会被误当成「短信也真发了」：
 *   EMAIL —— 走真实 SMTP 投递（配置了 skillhelper.mail.* 就真发邮件）。
 *   PHONE —— 目前是【开发模式】：验证码只写服务端日志、并在开启 echo 时回传前端，
 *            不会真的发短信。原因不是技术问题，而是短信通道需要企业实名 +
 *            签名报备 + 模板审核，个人项目拿不到资质。代码里留了 CodeNotifier
 *            接口，将来接入阿里云/腾讯云短信只需要新增一个实现类，上层不用改。
 */
public enum ContactChannel {

    /** 手机号 */
    PHONE("phone", "手机号"),

    /** 邮箱 */
    EMAIL("email", "邮箱");

    private final String key;
    private final String desc;

    ContactChannel(String key, String desc) {
        this.key = key;
        this.desc = desc;
    }

    public String getKey() {
        return key;
    }

    public String getDesc() {
        return desc;
    }

    /** 前端传小写字符串，解析失败返回 null，由调用方决定怎么提示 */
    public static ContactChannel parse(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = value.trim().toUpperCase();
        for (ContactChannel channel : values()) {
            if (channel.name().equals(normalized)) {
                return channel;
            }
        }
        return null;
    }
}
