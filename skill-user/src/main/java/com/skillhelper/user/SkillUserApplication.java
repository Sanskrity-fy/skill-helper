package com.skillhelper.user;

import com.skillhelper.user.config.MailProperties;
import com.skillhelper.user.config.VerifyCodeProperties;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.cloud.openfeign.EnableFeignClients;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-10-08 10:57
 * @project skill-helper
 * @fileName SkillUserApplication.java
 */

/**
 * skill-user 启动类。
 *
 * {@code @EnableConfigurationProperties} 显式注册两个配置类，而不是给它们加 @Component：
 *   配置类保持「纯数据」，不掺 Spring 注解；注册动作集中在启动类一处，
 *   看启动类就知道这个服务有哪些外部配置。
 * 为什么不用 @ConfigurationPropertiesScan 一把扫：
 *   扫描会把 config 包下所有带 @ConfigurationProperties 的类都注册进来，
 *   将来包里的工具类被误标就会莫名其妙变成 Bean。显式列出更可控。
 */
@SpringBootApplication
@EnableDiscoveryClient // 开启Nacos服务注册发现
@EnableFeignClients    // 开启Feign远程调用
@MapperScan("com.skillhelper.user.mapper") // mybatis扫描mapper
@EnableConfigurationProperties({MailProperties.class, VerifyCodeProperties.class})
public class SkillUserApplication {
    public static void main(String[] args) {
        SpringApplication.run(SkillUserApplication.class, args);
    }
}
