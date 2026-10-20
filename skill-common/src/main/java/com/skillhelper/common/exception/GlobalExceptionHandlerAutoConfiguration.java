package com.skillhelper.common.exception;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Import;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName GlobalExceptionHandlerAutoConfiguration.java
 */
/**
 * 全局异常处理器自动配置。
 *
 * 解决的问题：GlobalExceptionHandler 在 com.skillhelper.common.exception 包下，
 * 而各业务服务启动类在 com.skillhelper.xxx 包下，默认组件扫描扫不到该包，
 * 导致 @RestControllerAdvice 从未注册成 Bean，BizException 全部变成 HTTP 500。
 *
 * 通过自动配置模块化的方式注册，skill-user / skill-service / skill-order /
 * skill-pay / skill-rag 只要依赖 skill-common 就自动生效，无需修改各自启动类。
 *
 * 两处条件保护：
 * 1. ConditionalOnWebApplication(SERVLET)：skill-gateway 是 WebFlux 响应式应用
 *    （其 pom 特意排除了 spring-boot-starter-web），不能把 Servlet 语义的
 *    异常处理器注册进去。
 * 2. ConditionalOnMissingBean：若将来某个服务改用 scanBasePackages 手动扫描，
 *    手动注册的实例优先，本自动配置自动退让，避免出现两个 advice Bean。
 */
@AutoConfiguration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnMissingBean(GlobalExceptionHandler.class)
@Import(GlobalExceptionHandler.class)
public class GlobalExceptionHandlerAutoConfiguration {
}
