package com.skillhelper.user.auth;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.skillhelper.common.auth.PermissionProvider;
import com.skillhelper.user.entity.TPermission;
import com.skillhelper.user.entity.TRolePermission;
import com.skillhelper.user.entity.TUserRole;
import com.skillhelper.user.mapper.TPermissionMapper;
import com.skillhelper.user.mapper.TRoleMapper;
import com.skillhelper.user.mapper.TRolePermissionMapper;
import com.skillhelper.user.mapper.TUserRoleMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName DbPermissionProvider.java
 */
/**
 * 权限数据来源实现：查库 + Redis 缓存。
 *
 * 查询链路：
 *   t_user_role (userId → roleId)
 *   t_role_permission (roleId → permId)
 *   t_permission (permId → permCode)
 *
 * Redis 是【可选加速层】而非必需依赖：
 * 读写缓存全部 try/catch，Redis 未启动时自动降级为直接查库，
 * 只打 warn 日志，不影响登录与鉴权。
 * （当前环境 6379 未监听，正是靠这个降级才能正常跑。）
 *
 * 缓存 10 分钟。角色/权限绑定变更时会主动清缓存，见 evictUser / evictByRole。
 */
@Slf4j
@Service
public class DbPermissionProvider implements PermissionProvider {

    private static final String KEY_ROLE = "auth:roles:user:";
    private static final String KEY_PERM = "auth:perms:user:";
    private static final Duration TTL = Duration.ofMinutes(10);

    @Resource
    private TUserRoleMapper userRoleMapper;
    @Resource
    private TRolePermissionMapper rolePermissionMapper;
    @Resource
    private TPermissionMapper permissionMapper;
    @Resource
    private TRoleMapper roleMapper;

    private final ObjectProvider<StringRedisTemplate> redisProvider;

    public DbPermissionProvider(ObjectProvider<StringRedisTemplate> redisProvider) {
        this.redisProvider = redisProvider;
    }

    @Override
    public Set<String> getRoleCodes(Long userId) {
        if (userId == null) {
            return Set.of();
        }
        return cached(KEY_ROLE + userId, () -> queryRoleCodes(userId));
    }

    @Override
    public Set<String> getPermissionCodes(Long userId) {
        if (userId == null) {
            return Set.of();
        }
        return cached(KEY_PERM + userId, () -> queryPermissionCodes(userId));
    }

    /** 清单个用户的缓存：绑定用户角色后调用 */
    public void evictUser(Long userId) {
        evict(KEY_ROLE + userId);
        evict(KEY_PERM + userId);
    }

    /** 清某角色下所有用户的缓存：给角色改权限后调用 */
    public void evictByRole(Long roleId) {
        if (roleId == null) {
            return;
        }
        List<Long> userIds = userRoleMapper.selectList(
                        Wrappers.<TUserRole>lambdaQuery()
                                .eq(TUserRole::getRoleId, roleId)
                                .eq(TUserRole::getIsDeleted, 0))
                .stream()
                .map(TUserRole::getUserId)
                .filter(Objects::nonNull)
                .toList();
        userIds.forEach(this::evictUser);
    }

    // ------------------------------------------------------------------
    // 查库
    // ------------------------------------------------------------------

    private Set<String> queryRoleCodes(Long userId) {
        List<String> codes = roleMapper.selectRoleCodesByUserId(userId);
        if (codes == null) {
            return Set.of();
        }
        return codes.stream().filter(Objects::nonNull).collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private Set<String> queryPermissionCodes(Long userId) {
        Set<Long> roleIds = queryRoleIds(userId);
        if (roleIds.isEmpty()) {
            return Set.of();
        }

        List<TRolePermission> bindings = rolePermissionMapper.selectList(
                Wrappers.<TRolePermission>lambdaQuery().in(TRolePermission::getRoleId, roleIds));
        Set<Long> permIds = bindings.stream()
                .map(TRolePermission::getPermId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (permIds.isEmpty()) {
            return Set.of();
        }

        return permissionMapper.selectList(
                        Wrappers.<TPermission>lambdaQuery()
                                .in(TPermission::getId, permIds)
                                // TPermission 没有 @TableLogic，逻辑删除需手动过滤
                                .eq(TPermission::getIsDeleted, 0))
                .stream()
                .map(TPermission::getPermCode)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private Set<Long> queryRoleIds(Long userId) {
        return userRoleMapper.selectList(
                        Wrappers.<TUserRole>lambdaQuery()
                                .eq(TUserRole::getUserId, userId)
                                // TUserRole 没有 @TableLogic，逻辑删除必须手动过滤
                                .eq(TUserRole::getIsDeleted, 0))
                .stream()
                .map(TUserRole::getRoleId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
    }

    // ------------------------------------------------------------------
    // 缓存（全部 fail-soft）
    // ------------------------------------------------------------------

    private Set<String> cached(String key, Supplier<Set<String>> loader) {
        String cachedValue = readCache(key);
        if (cachedValue != null) {
            return splitToSet(cachedValue);
        }
        Set<String> loaded = loader.get();
        // 空集合也要写缓存（存空串），避免无角色用户每次都穿透到数据库
        writeCache(key, String.join(",", loaded));
        return loaded;
    }

    private String readCache(String key) {
        StringRedisTemplate redis = redisProvider.getIfAvailable();
        if (redis == null) {
            return null;
        }
        try {
            return redis.opsForValue().get(key);
        } catch (Exception e) {
            log.warn("读取权限缓存失败，降级为直接查库: key={}, err={}", key, e.getMessage());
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

    private void evict(String key) {
        StringRedisTemplate redis = redisProvider.getIfAvailable();
        if (redis == null) {
            return;
        }
        try {
            redis.delete(key);
        } catch (Exception e) {
            log.warn("清除权限缓存失败: key={}, err={}", key, e.getMessage());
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
