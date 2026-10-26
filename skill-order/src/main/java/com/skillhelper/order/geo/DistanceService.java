package com.skillhelper.order.geo;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.util.Locale;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-01-15 10:00
 * @project skill-helper
 * @fileName DistanceService.java
 */
/**
 * 买卖双方距离计算。
 *
 * 设计原则：**下单链路上的非核心依赖，永不抛异常、永不阻塞**。
 * 距离只用于展示与参考，算不出来就返回 null，绝不能让「高德挂了」变成「下不了单」。
 *
 * 三级策略：
 *   1. Redis 命中 → 直接返回（key 按坐标取整到 3 位小数 ≈ 100m，提高命中率）；
 *   2. 高德 Web 服务 API（需配置 amap.web-key，默认关闭）→ 驾车距离，更贴近实际；
 *   3. 本地 Haversine 直线距离 → 只依赖经纬度，不发任何外部请求。
 *
 * 为什么默认走第 3 级而不是第 2 级：
 *   本地开发/CI 不该因为没配 key 就失效，也不该让外部 HTTP 成为下单的必经环节。
 *   线上按需在 application.yml 里把 amap.enabled 打开即可升级成驾车距离。
 *
 * 为什么距离要落库（见 t_order_address.distance_m）而不是每次实时算：
 *   订单是「当时谈成的交易」，距离是当时的快照。
 *   半年后双方地址都换了，再去重算会把历史订单的距离改掉，争议时说不清。
 */
@Slf4j
@Service
public class DistanceService {

    /** 缓存 key 前缀：geo:dist:{lng1},{lat1}:{lng2},{lat2} */
    private static final String KEY_PREFIX = "geo:dist:";

    /** 坐标取整精度：3 位小数约 100 米，既能命中缓存又不至于把不同地点算成同一个 */
    private static final int COORD_SCALE = 3;

    private static final Duration TTL = Duration.ofDays(7);

    /** 地球平均半径（米） */
    private static final double EARTH_RADIUS_M = 6_371_000d;

    private final AmapProperties properties;

    /** Redis 是可选加速层：未启动时自动降级，不影响主流程（与权限缓存同一套路） */
    private final ObjectProvider<StringRedisTemplate> redisProvider;

    private final RestClient restClient;

    public DistanceService(AmapProperties properties, ObjectProvider<StringRedisTemplate> redisProvider) {
        this.properties = properties;
        this.redisProvider = redisProvider;

        int timeout = Math.max(200, properties.getTimeoutMs());
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(timeout);
        factory.setReadTimeout(timeout);
        this.restClient = RestClient.builder().requestFactory(factory).build();
        if (properties.isReady()) {
            log.info("高德距离计算已启用: url={}, timeout={}ms", properties.getDistanceUrl(), timeout);
        } else {
            log.info("高德距离计算未启用（amap.enabled=false 或 web-key 为空），距离将使用本地直线距离估算");
        }
    }

    /**
     * 计算两个坐标之间的距离。
     *
     * @return 距离（米，四舍五入到整数）；任一坐标为 null 时返回 null（表示不可计算）
     */
    public Integer distanceMeters(BigDecimal lng1, BigDecimal lat1,
                                  BigDecimal lng2, BigDecimal lat2) {
        if (!isValid(lng1, lat1) || !isValid(lng2, lat2)) {
            return null;
        }
        // 同一个点没必要算，也避免无意义的外部调用
        if (lng1.compareTo(lng2) == 0 && lat1.compareTo(lat2) == 0) {
            return 0;
        }

        String key = cacheKey(lng1, lat1, lng2, lat2);
        Integer cached = readCache(key);
        if (cached != null) {
            return cached;
        }

        Integer byAmap = properties.isReady() ? queryAmap(lng1, lat1, lng2, lat2) : null;
        if (byAmap != null) {
            writeCache(key, byAmap);
            return byAmap;
        }

        Integer byFormula = haversineMeters(lng1.doubleValue(), lat1.doubleValue(),
                lng2.doubleValue(), lat2.doubleValue());
        // 失败回落的估算值也缓存，避免高德异常期间每次下单都重算
        writeCache(key, byFormula);
        return byFormula;
    }

    /** 把米格式化成便于展示的文案，"3.2km" / "850m" / null */
    public static String formatDistance(Integer meters) {
        if (meters == null) {
            return null;
        }
        if (meters < 1000) {
            return meters + "m";
        }
        return BigDecimal.valueOf(meters)
                .divide(BigDecimal.valueOf(1000), 1, RoundingMode.HALF_UP)
                .toPlainString() + "km";
    }

    // ------------------------------------------------------------------
    // 高德
    // ------------------------------------------------------------------

    /**
     * 调用高德「测量两地距离」接口（v3/distance，type=1 驾车）。
     *
     * 返回结构：{"status":"1","results":[{"distance":"1234","duration":"600"}]}
     *   status=1 才代表成功；其它情况（key 失效、超配额、坐标超范围）一律当作失败并降级。
     */
    private Integer queryAmap(BigDecimal lng1, BigDecimal lat1, BigDecimal lng2, BigDecimal lat2) {
        try {
            String origins = format(lng1) + "," + format(lat1);
            String destination = format(lng2) + "," + format(lat2);

            JsonNode body = restClient.get()
                    .uri(properties.getDistanceUrl() + "?key={key}&origins={origins}&destination={destination}&type=1&strategy={strategy}",
                            properties.getWebKey(), origins, destination, properties.getStrategy())
                    .retrieve()
                    .body(JsonNode.class);

            if (body == null) {
                return null;
            }
            if (!"1".equals(body.path("status").asText())) {
                log.warn("高德距离接口返回非成功状态，降级为直线距离: info={}, infocode={}",
                        body.path("info").asText(), body.path("infocode").asText());
                return null;
            }
            JsonNode results = body.path("results");
            if (!results.isArray() || results.isEmpty()) {
                return null;
            }
            String distance = results.get(0).path("distance").asText();
            if (distance == null || distance.isBlank()) {
                return null;
            }
            return Integer.valueOf(distance.trim());
        } catch (NumberFormatException e) {
            log.warn("高德距离返回值无法解析，降级为直线距离: {}", e.getMessage());
            return null;
        } catch (Exception e) {
            // 超时、网络不可达、限流都在这里：只记日志，让调用方拿到估算值
            log.warn("调用高德距离接口失败，降级为直线距离: {}", e.getMessage());
            return null;
        }
    }

    // ------------------------------------------------------------------
    // 直线距离
    // ------------------------------------------------------------------

    /** Haversine 公式：球面两点最短距离。够用且零依赖，误差在公里级可忽略 */
    private static int haversineMeters(double lng1, double lat1, double lng2, double lat2) {
        double radLat1 = Math.toRadians(lat1);
        double radLat2 = Math.toRadians(lat2);
        double deltaLat = Math.toRadians(lat2 - lat1);
        double deltaLng = Math.toRadians(lng2 - lng1);

        double a = Math.sin(deltaLat / 2) * Math.sin(deltaLat / 2)
                + Math.cos(radLat1) * Math.cos(radLat2)
                * Math.sin(deltaLng / 2) * Math.sin(deltaLng / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return (int) Math.round(EARTH_RADIUS_M * c);
    }

    // ------------------------------------------------------------------
    // 缓存（全部 fail-soft）
    // ------------------------------------------------------------------

    private String cacheKey(BigDecimal lng1, BigDecimal lat1, BigDecimal lng2, BigDecimal lat2) {
        return KEY_PREFIX
                + coord(lng1) + "," + coord(lat1) + ":"
                + coord(lng2) + "," + coord(lat2);
    }

    private static String coord(BigDecimal value) {
        return value.setScale(COORD_SCALE, RoundingMode.HALF_UP).toPlainString();
    }

    private Integer readCache(String key) {
        StringRedisTemplate redis = redisProvider.getIfAvailable();
        if (redis == null) {
            return null;
        }
        try {
            String value = redis.opsForValue().get(key);
            return (value == null || value.isBlank()) ? null : Integer.valueOf(value.trim());
        } catch (Exception e) {
            log.warn("读取距离缓存失败（不影响结果）: key={}, err={}", key, e.getMessage());
            return null;
        }
    }

    private void writeCache(String key, Integer meters) {
        if (meters == null) {
            return;
        }
        StringRedisTemplate redis = redisProvider.getIfAvailable();
        if (redis == null) {
            return;
        }
        try {
            redis.opsForValue().set(key, String.valueOf(meters), TTL);
        } catch (Exception e) {
            log.warn("写入距离缓存失败（不影响结果）: key={}, err={}", key, e.getMessage());
        }
    }

    // ------------------------------------------------------------------
    // 工具
    // ------------------------------------------------------------------

    private static boolean isValid(BigDecimal lng, BigDecimal lat) {
        if (lng == null || lat == null) {
            return false;
        }
        // 顺便挡掉 0,0 —— 那通常是"没解析出坐标"的占位值，算出来是几千公里
        if (lng.compareTo(BigDecimal.ZERO) == 0 && lat.compareTo(BigDecimal.ZERO) == 0) {
            return false;
        }
        return lng.abs().compareTo(BigDecimal.valueOf(180)) <= 0
                && lat.abs().compareTo(BigDecimal.valueOf(90)) <= 0;
    }

    private static String format(BigDecimal value) {
        // 高德要求 "经度,纬度" 六位小数，多余位数它自己会截断
        return String.format(Locale.ROOT, "%.6f", value.doubleValue());
    }
}
