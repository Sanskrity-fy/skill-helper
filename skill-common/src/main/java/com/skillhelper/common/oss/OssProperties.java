package com.skillhelper.common.oss;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-10-21 09:40
 * @project skill-helper
 * @fileName OssProperties.java
 */
/**
 * 阿里云 OSS 配置项，对应 application.yml 里的 aliyun.oss.*
 *
 * 原来的写法是 skill-user 里一个带 @Value 的 @Configuration，只能被 user 模块自己用。
 * 改成 @ConfigurationProperties 后，任何依赖 skill-common 的服务只要在 yml 里写了
 * aliyun.oss.endpoint / bucketName 就会自动装配 OSS 客户端（见 OssAutoConfiguration）。
 */
@Data
@ConfigurationProperties(prefix = "aliyun.oss")
public class OssProperties {

    /** 地域节点，如 oss-cn-shenzhen.aliyuncs.com */
    private String endpoint;

    /** AccessKeyId */
    private String accessKeyId;

    /** AccessKeySecret */
    private String accessKeySecret;

    /** Bucket 名称 */
    private String bucketName;
}
