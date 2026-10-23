package com.skillhelper.pay.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName AlipayProperties.java
 */
/**
 * 支付宝沙箱配置。
 *
 * 密钥类配置放在 application-dev-secret.yml（已被 .gitignore 忽略），
 * 这里只做绑定，不在 application.yml 里写死任何密钥。
 *
 * 沙箱控制台：https://open.alipay.com/develop/sandbox/app
 * 需要填的四个值：app-id、private-key（应用私钥）、alipay-public-key（支付宝公钥）、
 * 以及可选的 notify-url / return-url。
 */
@Data
@ConfigurationProperties(prefix = "alipay")
public class AlipayProperties {

    /** 沙箱应用 APPID */
    private String appId;

    /** 应用私钥（PKCS8，单行 base64，不带 BEGIN/END 头） */
    private String privateKey;

    /** 支付宝公钥（不是应用公钥） */
    private String alipayPublicKey;

    /** 网关地址：新沙箱用 openapi-sandbox.dl.alipaydev.com，老沙箱用 openapi.alipaydev.com */
    private String gatewayUrl = "https://openapi-sandbox.dl.alipaydev.com/gateway.do";

    /** 签名算法：RSA2（推荐） */
    private String signType = "RSA2";

    /** 异步通知地址：必须公网可访问；本地开发只能用内网穿透，否则走「主动查询」兜底 */
    private String notifyUrl;

    /** 同步跳转地址：支付宝支付完成后浏览器跳到这个前端页面 */
    private String returnUrl;

    /** 订单标题前缀 */
    private String subjectPrefix = "技能订单";

    /** 是否已配置齐全（缺任意一项都无法发起支付，接口会直接给出提示） */
    public boolean isReady() {
        return notBlank(appId) && notBlank(privateKey) && notBlank(alipayPublicKey);
    }

    private static boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }
}
