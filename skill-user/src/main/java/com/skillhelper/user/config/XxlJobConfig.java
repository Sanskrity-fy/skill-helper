package com.skillhelper.user.config;

import com.xxl.job.core.executor.impl.XxlJobSpringExecutor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName XxlJobConfig.java
 */
/**
 * XXL-JOB 执行器（Executor）配置。
 *
 * 【为什么用 @ConditionalOnProperty 包一层，而不是无条件装配】
 *   执行器启动时会起一个内嵌 Netty 服务（默认 9999）并向调度中心注册。
 *   本地开发、单元测试、以及「只想启动服务看接口」的场景根本不需要调度中心，
 *   无条件装配的结果是每次启动都刷一堆「注册失败，重试中」的日志，
 *   更糟的是端口 9999 被占用时整个服务起不来。
 *   所以默认 xxl.job.enabled=false，只有真正跑统计任务的环境才打开。
 *
 * 【XXL-JOB 的两个角色，别混】
 *   - 调度中心 xxl-job-admin：独立部署的 Web 应用，负责 cron 与触发（本项目里它不是微服务之一）；
 *   - 执行器：就是本服务内的这个 Bean，被调度中心 HTTP 回调触发 @XxlJob 方法。
 *   部署步骤见 scripts/xxl-job-deploy.md。
 *
 * 【为什么执行器挂在 skill-user 上】
 *   统计汇总的落地表在 user_db，写入方就该是 skill-user。
 *   挂到 order 或 service 上会让另外两边的库出现「跨库写」，破坏拆库边界。
 *
 * 版本：xxl-job-core 2.4.2（与调度中心版本必须一致，否则注册/回调协议会不兼容）。
 */
@Configuration
@ConditionalOnProperty(prefix = "xxl.job", name = "enabled", havingValue = "true")
public class XxlJobConfig {

    private static final Logger log = LoggerFactory.getLogger(XxlJobConfig.class);

    @Value("${xxl.job.admin.addresses}")
    private String adminAddresses;

    @Value("${xxl.job.access-token:}")
    private String accessToken;

    @Value("${xxl.job.executor.appname}")
    private String appname;

    @Value("${xxl.job.executor.address:}")
    private String address;

    @Value("${xxl.job.executor.ip:}")
    private String ip;

    @Value("${xxl.job.executor.port:9999}")
    private int port;

    @Value("${xxl.job.executor.logpath:./logs/xxl-job/jobhandler}")
    private String logPath;

    @Value("${xxl.job.executor.logretentiondays:30}")
    private int logRetentionDays;

    @Bean
    public XxlJobSpringExecutor xxlJobExecutor() {
        log.info("初始化 XXL-JOB 执行器：appname={}, admin={}, port={}", appname, adminAddresses, port);
        XxlJobSpringExecutor executor = new XxlJobSpringExecutor();
        executor.setAdminAddresses(adminAddresses);
        executor.setAccessToken(accessToken);
        executor.setAppname(appname);
        // address 为空时执行器用 ip:port 自己拼；本地开发留空即可
        executor.setAddress(address);
        executor.setIp(ip);
        executor.setPort(port);
        executor.setLogPath(logPath);
        executor.setLogRetentionDays(logRetentionDays);
        return executor;
    }
}
