package com.skillhelper.common.auth;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName JwtProperties.java
 */
/**
 * JWT 配置项，对应 application-dev-secret.yml 中的 jwt.* 。
 *
 * 注意：网关与各业务服务必须使用【同一个 secret】，否则网关签发的 token
 * 在业务侧无法解析。生产环境应通过环境变量注入，不要硬编码在 yml 里。
 */
@Data
@ConfigurationProperties(prefix = "jwt")
public class JwtProperties {

    /**
     * HS256 签名密钥。
     * jjwt 0.12.x 要求 HS256 密钥至少 256 bit（32 字节），
     * 否则 Keys.hmacShaKeyFor 会抛 WeakKeyException。
     */
    @NotBlank(message = "jwt.secret 未配置：请确认 application-dev-secret.yml 存在")
    private String secret;

    /** token 有效期（分钟） */
    @NotNull(message = "jwt.expireMinutes 不能为空")
    @Min(value = 1, message = "token有效期必须大于0分钟")
    private long expireMinutes;

    /** 签发者，可选 */
    @NotBlank(message = "jwt.issuer 不能为空")
    private String issuer;
}

