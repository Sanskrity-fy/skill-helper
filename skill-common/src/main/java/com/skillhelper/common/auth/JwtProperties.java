package com.skillhelper.common.auth;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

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
 * 注意 @Validated：Spring Boot 只有在类上标注了 @Validated 时才会执行
 * @ConfigurationProperties 的 JSR-303 校验，缺了它下面的 @NotBlank / @Min 全部不生效
 * （secret 为空会一路走到 JwtUtil 才报「长度不足」，报错信息很难定位）。
 */
@Data
@Validated
@ConfigurationProperties(prefix = "jwt")
public class JwtProperties {

    /**
     * HS256 签名密钥。
     * jjwt 0.12.x 要求 HS256 密钥至少 256 bit（32 字节），
     * 否则 Keys.hmacShaKeyFor 会抛 WeakKeyException。
     */
    @NotBlank(message = "jwt.secret 未配置：请确认 application-dev-secret.yml 存在")
    private String secret;

    /**
     * token 有效期（分钟）。
     * 不是密钥，给 Java 默认值即可：这样 5 个业务服务即便没在 yml 里写这一项也能启动，
     * 不必把非敏感配置塞进 gitignore 的敏感文件里。
     */
    @Min(value = 1, message = "token有效期必须大于0分钟")
    private long expireMinutes = 120;

    /** 签发者（非敏感，同样给默认值） */
    private String issuer = "skill-helper";
}

