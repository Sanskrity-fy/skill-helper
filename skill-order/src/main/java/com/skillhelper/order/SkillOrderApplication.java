package com.skillhelper.order;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.cloud.openfeign.EnableFeignClients;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-10-08 11:33
 * @project skill-helper
 * @fileName SkillOrderApplication.java
 */
@SpringBootApplication
@EnableDiscoveryClient // 开启Nacos服务注册发现
@EnableFeignClients    // 开启Feign远程调用
@MapperScan("com.skillhelper.order.mapper") // mybatis扫描mapper
public class SkillOrderApplication {
    public static void main(String[] args) {
        SpringApplication.run(SkillOrderApplication.class, args);
    }
}