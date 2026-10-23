package com.skillhelper.pay.config;

import com.alipay.api.AlipayClient;
import com.alipay.api.DefaultAlipayClient;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName AlipayConfig.java
 */
/**
 * 支付宝客户端装配。
 *
 * DefaultAlipayClient 的七个参数含义（顺序容易记错，这里写清楚）：
 *   gatewayUrl      沙箱网关地址
 *   appId           沙箱应用 APPID
 *   privateKey      应用私钥（我方签名用）
 *   format          json
 *   charset         UTF-8
 *   alipayPublicKey 支付宝公钥（验签支付宝的响应/通知用，不是应用公钥！）
 *   signType        RSA2
 *
 * 注意：即使配置没填全也照样装配客户端（值为 null），
 * 由业务层用 isReady() 判断并给出「请先在 secret 里配置」的明确提示，
 * 而不是让服务在启动阶段就因为缺少配置而失败 —— 其它功能还能正常用。
 */
@Slf4j
@Configuration
@EnableConfigurationProperties(AlipayProperties.class)
public class AlipayConfig {

    @Resource
    private AlipayProperties properties;

    @Bean
    public AlipayClient alipayClient() {
        if (!properties.isReady()) {
            log.warn("支付宝配置不完整（app-id / private-key / alipay-public-key），支付功能不可用；" +
                    "请在 application-dev-secret.yml 的 alipay 节点下补齐");
        }
        return new DefaultAlipayClient(
                properties.getGatewayUrl(),
                properties.getAppId(),
                properties.getPrivateKey(),
                "json",
                "UTF-8",
                properties.getAlipayPublicKey(),
                properties.getSignType());
    }
}
