package com.skillhelper.service.auth;

import com.skillhelper.common.auth.AuthInfo;
import com.skillhelper.common.auth.PermissionProvider;
import com.skillhelper.common.result.Result;
import com.skillhelper.service.client.UserAuthClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-10-21 09:58
 * @project skill-helper
 * @fileName RemotePermissionProvider.java
 */
/**
 * skill-service 的权限数据来源：远程调用 skill-user 的内部接口。
 *
 * 为什么需要它：
 * 1. AuthInterceptor 只在「服务提供 PermissionProvider 实现」时才做权限码校验，
 *    没有实现时只会 warn 一句然后放行 —— 类目接口的 @RequiresPermission 之前就是这样被跳过的。
 * 2. 发布技能要判断「是不是卖家(provider)角色」，角色数据在 user_db，本服务不该直连。
 *
 * 缓存策略与 skill-user 的 DbPermissionProvider 完全一致（key 前缀 + 逗号分隔 + 10 分钟）：
 * 两个服务连的是同一个 Redis(db 0)，所以共用同一份缓存，
 * user 模块改完角色/权限后按原有逻辑清 key，本服务立刻就能看到新结果，不需要自己再写失效逻辑。
 * Redis 不可用时自动降级为每次 Feign 调用（多一次 RPC，但不影响正确性）。
 */
@Slf4j
@Service
public class RemotePermissionProvider implements PermissionProvider {

    private static final String KEY_ROLE = "auth:roles:user:";
    private static final String KEY_PERM = "auth:perms:user:";
    private static final Duration TTL = Duration.ofMinutes(10);

    private final ObjectProvider<UserAuthClient> userAuthClientProvider;
    private final ObjectProvider<StringRedisTemplate> redisProvider;

    /**
     * 注意 UserAuthClient 用 ObjectProvider 注入，不能直接注入。
     *
     * 直接注入会形成 Spring 启动期循环依赖（实测报错，链条如下）：
     *   RemotePermissionProvider → UserAuthClient(Feign) → EnableWebMvcConfiguration
     *   → authWebMvcConfigurer → (PermissionProvider) RemotePermissionProvider
     * 因为 Feign 客户端创建时需要 WebMvc 的转换服务，而 WebMvcConfigurer 又需要本类。
     * ObjectProvider 是懒解析：注入时不实例化 Feign 客户端，循环链就断开了。
     */
    public RemotePermissionProvider(ObjectProvider<UserAuthClient> userAuthClientProvider,
                                    ObjectProvider<StringRedisTemplate> redisProvider) {
        this.userAuthClientProvider = userAuthClientProvider;
        this.redisProvider = redisProvider;
    }

    @Override
    public Set<String> getRoleCodes(Long userId) {
        if (userId == null) {
            return Set.of();
        }
        return cached(KEY_ROLE + userId, userId, AuthInfo::getRoleCodes);
    }

    @Override
    public Set<String> getPermissionCodes(Long userId) {
        if (userId == null) {
            return Set.of();
        }
        return cached(KEY_PERM + userId, userId, AuthInfo::getPermissionCodes);
    }

    // ------------------------------------------------------------------
    // 内部实现
    // ------------------------------------------------------------------

    private Set<String> cached(String key, Long userId, Function<AuthInfo, Set<String>> picker) {
        String cachedValue = readCache(key);
        if (cachedValue != null) {
            return splitToSet(cachedValue);
        }

        AuthInfo authInfo = fetch(userId);
        Set<String> loaded = authInfo == null ? null : picker.apply(authInfo);
        if (loaded == null) {
            loaded = Set.of();
        }
        // 失败的结果不写缓存：user 服务刚启动/网络抖动时，不能把「空权限」缓存 10 分钟
        if (authInfo != null) {
            writeCache(key, String.join(",", loaded));
        }
        return loaded;
    }

    private AuthInfo fetch(Long userId) {
        UserAuthClient userAuthClient = userAuthClientProvider.getIfAvailable();
        if (userAuthClient == null) {
            log.warn("未装配 UserAuthClient（Feign 未启用），无法远程查询角色/权限: userId={}", userId);
            return null;
        }
        try {
            Result<AuthInfo> result = userAuthClient.getAuthInfo(userId);
            if (result == null || result.getData() == null) {
                log.warn("skill-user 返回的权限信息为空: userId={}, code={}", userId,
                        result == null ? null : result.getCode());
                return null;
            }
            return result.getData();
        } catch (Exception e) {
            // 失败一律按「无权限」处理（fail-closed）：
            // 宁可让卖家暂时发不了技能，也不能因为 user 服务挂了就把权限校验放行。
            log.warn("调用 skill-user 查询角色/权限失败，本次按无权限处理: userId={}, err={}",
                    userId, e.getMessage());
            return null;
        }
    }

    private String readCache(String key) {
        StringRedisTemplate redis = redisProvider.getIfAvailable();
        if (redis == null) {
            return null;
        }
        try {
            return redis.opsForValue().get(key);
        } catch (Exception e) {
            log.warn("读取权限缓存失败（降级为远程调用）: key={}, err={}", key, e.getMessage());
            return null;
        }
    }

    private void writeCache(String key, String value) {
        StringRedisTemplate redis = redisProvider.getIfAvailable();
        if (redis == null) {
            return;
        }
        try {
            redis.opsForValue().set(key, value, TTL);
        } catch (Exception e) {
            log.warn("写入权限缓存失败（不影响鉴权结果）: key={}, err={}", key, e.getMessage());
        }
    }

    private static Set<String> splitToSet(String value) {
        if (value == null || value.isBlank()) {
            return Set.of();
        }
        return Arrays.stream(value.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }
}
