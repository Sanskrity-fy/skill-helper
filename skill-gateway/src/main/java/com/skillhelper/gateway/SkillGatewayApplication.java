package com.skillhelper.gateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-10-08 11:25
 * @project skill-helper
 * @fileName SkillGatewayApplication.java
 */
@SpringBootApplication
@EnableDiscoveryClient
public class SkillGatewayApplication {
    public static void main(String[] args) {
        SpringApplication.run(SkillGatewayApplication.class, args);
    }
}