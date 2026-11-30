package com.skillhelper.rag.auth;

import com.skillhelper.common.auth.AuthInfo;
import com.skillhelper.common.auth.PermissionProvider;
import com.skillhelper.common.result.Result;
import com.skillhelper.rag.client.UserAuthClient;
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
 * @project skill-helper
 * @fileName RemotePermissionProvider.java
 */

/**
 * skill-rag 的角色 / 权限数据来源（实现 skill-common 的 PermissionProvider SPI）。
 *
 * 为什么这个类不能省：
 *   AuthInterceptor 的规则是「标注了 @RequiresPermission 且本服务提供了 PermissionProvider
 *   实现时才校验权限；没提供实现只 warn 一句就放行」。
 *   也就是说，如果 RAG 服务不实现这个接口，管理端的
 *   「重建知识库 / 改系统提示词 / 增删违规词」会变成任何登录用户都能调用的接口。
 *   这不是可选的优化项，是必须补上的安全缺口。
 *
 * 缓存直接复用 skill-user 写的 key（auth:roles:user:{id} / auth:perms:user:{id}）：
 *   两个服务连同一个 Redis，user 模块改完角色后按原有逻辑清 key，本服务立即看到新结果，
 *   不需要自己再维护一套失效逻辑。Redis 不可用时降级为每次 Feign，不影响正确性。
 *
 * 这里和 skill-service 的 RemotePermissionProvider 是同一套实现思路，
 * 复制而不是共用到 skill-common 的原因：共用需要给 skill-common 引入
 * openfeign + redis 依赖，那会让所有服务（包括不需要鉴权的网关）都被迫带上它们。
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
     * 两个依赖都用 ObjectProvider 懒注入，不能直接注入。
     *
     * 直接注入会形成启动期循环依赖：
     *   RemotePermissionProvider → UserAuthClient(Feign) → WebMvc 转换服务
     *   → AuthWebMvcAutoConfiguration 注册的拦截器 → (PermissionProvider) 本类。
     * ObjectProvider 是懒解析，注入时不创建 Feign 客户端，循环链就断了。
     * （这个是 skill-service 上实测踩出来的，直接照搬结论。）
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
        // 失败结果不写缓存：user 服务刚启动或网络抖动时，
        // 不能把「空权限」缓存 10 分钟，那会让管理员在这段时间里怎么点都是 403
        if (authInfo != null) {
            writeCache(key, String.join(",", loaded));
        }
        return loaded;
    }

    private AuthInfo fetch(Long userId) {
        UserAuthClient client = userAuthClientProvider.getIfAvailable();
        if (client == null) {
            log.warn("未装配 UserAuthClient（Feign 未启用），无法远程查询角色/权限: userId={}", userId);
            return null;
        }
        try {
            Result<AuthInfo> result = client.getAuthInfo(userId);
            if (result == null || result.getData() == null) {
                log.warn("skill-user 返回的权限信息为空: userId={}, code={}", userId,
                        result == null ? null : result.getCode());
                return null;
            }
            return result.getData();
        } catch (Exception e) {
            // fail-closed：宁可让管理员暂时改不了提示词，也不能因为 user 服务挂了就把鉴权放行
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
