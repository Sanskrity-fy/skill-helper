package com.skillhelper.common.auth;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName AuthWebMvcAutoConfiguration.java
 */
/**
 * 注册鉴权拦截器的自动配置。
 *
 * 两处条件保护（缺一不可）：
 * 1. ConditionalOnWebApplication(SERVLET)：skill-gateway 是 WebFlux 响应式应用，
 *    其 pom 特意排除了 spring-boot-starter-web，不能注册 Servlet 语义的拦截器。
 * 2. ConditionalOnClass(WebMvcConfigurer)：WebMvcConfigurer 在 spring-webmvc 中，
 *    网关的 classpath 上没有它。本条件让 Spring Boot 在读取自动配置元数据阶段
 *    就跳过本类，避免类加载期 NoClassDefFoundError。
 *
 * PermissionProvider 用 ObjectProvider 注入：允许服务不提供实现（此时只认证不鉴权）。
 */
@AutoConfiguration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnClass(WebMvcConfigurer.class)
public class AuthWebMvcAutoConfiguration {

    @Bean
    public WebMvcConfigurer authWebMvcConfigurer(ObjectProvider<PermissionProvider> permissionProviderProvider) {
        PermissionProvider permissionProvider = permissionProviderProvider.getIfAvailable();
        return new WebMvcConfigurer() {
            @Override
            public void addInterceptors(InterceptorRegistry registry) {
                registry.addInterceptor(new AuthInterceptor(permissionProvider))
                        .addPathPatterns("/**");
            }
        };
    }
}
