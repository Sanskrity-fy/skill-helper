package com.skillhelper.common.oss;

import com.aliyun.oss.OSS;
import com.aliyun.oss.OSSClientBuilder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.web.multipart.MultipartFile;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-10-21 09:44
 * @project skill-helper
 * @fileName OssAutoConfiguration.java
 */
/**
 * OSS 自动配置：只要服务满足下面条件，就会自动拥有 OSS / OssUtil 两个 Bean。
 *
 * 三重条件保护，缺一不可：
 * 1. ConditionalOnClass({OSS.class, MultipartFile.class})：
 *    gateway 排除了 spring-boot-starter-web，classpath 上没有 MultipartFile，
 *    本类的条件在类加载前就被否掉，不会出现 NoClassDefFoundError。
 *    注意：这条条件依赖「aliyun-sdk-oss 在 classpath 上」。该 jar 由 skill-common 传递依赖提供，
 *    若启动时报
 *      A component required a bean of type 'com.skillhelper.common.oss.OssUtil' that could not be found
 *    而 aliyun.oss.* 明明配好了，八成是 IDE 的 Maven 依赖没重新导入（jar 不在运行 classpath 上），
 *    条件被判否 → 整个自动配置被跳过。IDEA 里点 Maven 面板的 Reload All Maven Projects 即可。
 * 2. ConditionalOnProperty(aliyun.oss.endpoint)：没配 OSS 的服务（gateway、order、
 *    pay、rag）直接跳过，不会因为缺少 endpoint 而启动失败。
 * 3. ConditionalOnMissingBean：业务服务若想自己定制 OSS 客户端，自定义 Bean 优先。
 *
 * 用完要把 OSS 客户端关掉（destroyMethod = shutdown），否则连接池会随关闭钩子泄漏。
 */
@Slf4j
@AutoConfiguration
@ConditionalOnClass({OSS.class, MultipartFile.class})
@ConditionalOnProperty(prefix = "aliyun.oss", name = {"endpoint", "bucketName"})
@EnableConfigurationProperties(OssProperties.class)
public class OssAutoConfiguration {

    @Bean(destroyMethod = "shutdown")
    @ConditionalOnMissingBean(OSS.class)
    public OSS ossClient(OssProperties properties) {
        log.info("初始化 OSS 客户端: endpoint={}, bucket={}", properties.getEndpoint(), properties.getBucketName());
        return new OSSClientBuilder().build(
                properties.getEndpoint(), properties.getAccessKeyId(), properties.getAccessKeySecret());
    }

    @Bean
    @ConditionalOnMissingBean(OssUtil.class)
    public OssUtil ossUtil(OSS ossClient, OssProperties properties) {
        return new OssUtil(ossClient, properties);
    }
}
