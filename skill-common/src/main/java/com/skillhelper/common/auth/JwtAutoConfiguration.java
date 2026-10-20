package com.skillhelper.common.auth;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName JwtAutoConfiguration.java
 */
/**
 * JWT 工具自动配置。
 *
 * 不加任何 Web 类型条件，因为网关（WebFlux）和各业务服务（Servlet）都需要 JwtUtil：
 * 网关用它校验 token，业务服务用它签发 token。
 *
 * 注册方式见 META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports ——
 * skill-common 不在各服务的组件扫描路径下，只能靠自动配置注册 Bean。
 */
@AutoConfiguration
@EnableConfigurationProperties(JwtProperties.class)
public class JwtAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public JwtUtil jwtUtil(JwtProperties jwtProperties) {
        return new JwtUtil(jwtProperties);
    }
}
