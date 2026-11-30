package com.skillhelper.rag.service;

import com.skillhelper.common.auth.PermissionProvider;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Set;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName RoleResolver.java
 */

/**
 * 决定「这次问答用哪一套系统提示词」。
 *
 * 需求是「系统提示词分 3 个角色，角色不一样提示词不一样」，所以这里要能把
 * 「一个用户」映射成「一个角色码」。项目里角色码是 customer / provider / admin
 * （见 sql/rbac.sql 的 t_role），与提示词表的 role_code 一一对应，不需要第二张映射表。
 *
 * 三个决策点：
 * 1) 优先尊重前端传的视角。
 *    一个人可以同时是服务商和买家，他打开面板时想看哪套解释是他的自由。
 *    但传上来的值必须在他真实拥有的角色集合里，否则忽略——
 *    这一步防止「改一下请求体就能拿到管理员提示词」。
 * 2) 前端没传或传了不合法时的兜底优先级：admin &gt; provider &gt; customer。
 *    管理员通常也是平台的深度用户，默认给他信息量最大的那套更合适。
 * 3) 查不到角色（user 服务不可用）时降级成 customer。
 *    这里刻意 fail-open 到权限最小的角色：客服提示词不涉及任何后台信息，
 *    降级过去不会泄露东西，只是回答的视角偏买家。
 */
@Slf4j
@Service
public class RoleResolver {

    /** 与 t_role.role_code 一致 */
    public static final String ROLE_CUSTOMER = "customer";
    public static final String ROLE_PROVIDER = "provider";
    public static final String ROLE_ADMIN = "admin";

    /** 用户可以主动选择的视角（普通会员 user 没有专属提示词，归入 customer） */
    private static final Set<String> CHAT_ROLES = Set.of(ROLE_CUSTOMER, ROLE_PROVIDER, ROLE_ADMIN);

    private final PermissionProvider permissionProvider;

    public RoleResolver(PermissionProvider permissionProvider) {
        this.permissionProvider = permissionProvider;
    }

    /**
     * @param userId       当前用户
     * @param preferredRole 前端希望使用的视角，可为 null
     * @return 最终生效的角色码，一定是三个之一
     */
    public String resolve(Long userId, String preferredRole) {
        Set<String> owned = ownedRoles(userId);

        String preferred = normalize(preferredRole);
        if (preferred != null && owned.contains(preferred)) {
            return preferred;
        }
        if (owned.contains(ROLE_ADMIN)) {
            return ROLE_ADMIN;
        }
        if (owned.contains(ROLE_PROVIDER)) {
            return ROLE_PROVIDER;
        }
        return ROLE_CUSTOMER;
    }

    /** 当前用户可选的全部视角，前端用它渲染视角切换按钮；空集合时退化为只有客户视角 */
    public Set<String> selectableRoles(Long userId) {
        Set<String> owned = ownedRoles(userId);
        Set<String> result = new java.util.LinkedHashSet<>();
        for (String role : new String[]{ROLE_ADMIN, ROLE_PROVIDER, ROLE_CUSTOMER}) {
            if (owned.contains(role)) {
                result.add(role);
            }
        }
        if (result.isEmpty()) {
            result.add(ROLE_CUSTOMER);
        }
        return result;
    }

    private Set<String> ownedRoles(Long userId) {
        if (userId == null) {
            return Set.of();
        }
        try {
            Set<String> roles = permissionProvider.getRoleCodes(userId);
            return roles == null ? Set.of() : roles;
        } catch (Exception e) {
            log.warn("查询用户角色失败，问答视角降级为 customer: userId={}, err={}", userId, e.getMessage());
            return Set.of();
        }
    }

    private String normalize(String roleCode) {
        if (roleCode == null || roleCode.isBlank()) {
            return null;
        }
        String value = roleCode.trim().toLowerCase();
        // 普通会员(user) 在问答里按客户处理：它没有独立的系统提示词
        if ("user".equals(value)) {
            return ROLE_CUSTOMER;
        }
        return CHAT_ROLES.contains(value) ? value : null;
    }
}
