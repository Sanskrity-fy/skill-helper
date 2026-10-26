package com.skillhelper.order.geo;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-01-15 10:00
 * @project skill-helper
 * @fileName AmapProperties.java
 */
/**
 * 高德地图（Web 服务 API）配置。
 *
 * 【两种 key 不是一回事，别混】
 *   - JS API key：给浏览器里的地图控件用，要绑定域名白名单（前端配）；
 *   - Web 服务 key：给后端算距离用，走服务端 IP 白名单（就是本配置里的 web-key）。
 * 两者在控制台是两个独立的应用，不能互相替代。
 *
 * 【默认关闭】
 * enabled 默认 false，webKey 留空 —— 此时距离计算自动降级成「Haversine 直线距离」，
 * 只依赖两个地址的经纬度，不发任何外部请求。
 * 这样做的原因：本地开发/CI 不应该因为没配高德 key 就启动失败，
 * 也不该让「算距离」成为下单链路上的强依赖。
 *
 * 打开后仍然只是「更准」，不是「必需」：接口超时或报错都会自动回落到直线距离。
 */
@Data
@Component
@ConfigurationProperties(prefix = "amap")
public class AmapProperties {

    /** 是否启用高德 Web 服务 API 计算驾车距离 */
    private boolean enabled = false;

    /** 高德 Web 服务 key（不是 JS API key） */
    private String webKey;

    /** 距离测量接口地址 */
    private String distanceUrl = "https://restapi.amap.com/v3/distance";

    /** 单次调用超时（毫秒）。取值偏小是刻意的：这是下单链路，宁可降级也不能卡住 */
    private int timeoutMs = 800;

    /**
     * 路径规划策略：0 速度优先 / 1 费用优先 / 2 距离优先 / 3 不走高速 ...
     * 默认 0。本项目只用来估算「双方相距多远」，用默认值即可。
     */
    private String strategy = "0";

    /** 配置齐全才真正调用；否则走本地直线距离 */
    public boolean isReady() {
        return enabled && webKey != null && !webKey.isBlank();
    }
}
