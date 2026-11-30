package com.skillhelper.rag;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.cloud.openfeign.EnableFeignClients;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-10-08 11:32
 * @project skill-helper
 * @fileName SkillRagApplication.java
 */

/**
 * RAG 智能问答服务启动类。
 *
 * 注解说明：
 * - {@code @EnableDiscoveryClient}：注册到 Nacos，网关通过 lb://skill-rag 转发 /rag/**
 * - {@code @EnableFeignClients}：查用户角色 → skill-user 的 /internal/auth/{id}
 * - {@code @MapperScan}：MyBatis-Plus Mapper 扫描
 * - {@code @ConfigurationPropertiesScan}：让 RagAiProperties 被识别。
 *   没有它的话 @ConfigurationProperties 类不会被注册成 Bean，
 *   注入时会报「找不到 RagAiProperties 类型的 Bean」——
 *   这也是为什么这里必须显式加上它（没加 @Component 在这些类上，
 *   是为了让配置类保持"纯数据"，不掺 Spring 注解）。
 */
@SpringBootApplication
@EnableDiscoveryClient // 开启Nacos服务注册发现
@EnableFeignClients    // 开启Feign远程调用
@MapperScan("com.skillhelper.rag.mapper") // mybatis扫描mapper
@ConfigurationPropertiesScan("com.skillhelper.rag.config")
public class SkillRagApplication {
    public static void main(String[] args) {
        SpringApplication.run(SkillRagApplication.class, args);
    }
}
