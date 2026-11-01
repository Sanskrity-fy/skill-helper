package com.skillhelper.service;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-10-08 11:30
 * @project skill-helper
 * @fileName SkillServiceApplication.java
 */
/**
 * 技能服务启动类。
 *
 * @EnableScheduling 是 optimize_v2 新增的，原因：
 * ConsultPusher 依赖一个每 20 秒的定时任务给 SSE 长连接发心跳。
 * 链路中间隔着网关和 frp 反向代理，任何一层的空闲超时都可能悄悄掐断连接，
 * 而这类断开不会通知前端。心跳既保活，也让前端能通过「心跳缺失」发现异常。
 */
@SpringBootApplication
@EnableDiscoveryClient // 开启Nacos服务注册发现
@EnableFeignClients    // 开启Feign远程调用
@EnableScheduling      // 开启定时任务（SSE 心跳保活）
@MapperScan("com.skillhelper.service.mapper") // mybatis扫描mapper
public class SkillServiceApplication {
    public static void main(String[] args) {
        SpringApplication.run(SkillServiceApplication.class, args);
    }
}
