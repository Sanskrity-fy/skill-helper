package com.skillhelper.user;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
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

@SpringBootApplication
@EnableDiscoveryClient // 开启Nacos服务注册发现
@EnableFeignClients    // 开启Feign远程调用
@MapperScan("com.skillhelper.user.mapper") // mybatis扫描mapper
public class SkillUserApplication {
    public static void main(String[] args) {
        SpringApplication.run(SkillUserApplication.class, args);
    }
}
