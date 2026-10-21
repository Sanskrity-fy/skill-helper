package com.skillhelper.common.auth;

import lombok.Data;

import java.util.Set;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-10-21 09:46
 * @project skill-helper
 * @fileName AuthInfo.java
 */
/**
 * 某个用户的角色码 + 权限码快照。
 *
 * 放在 skill-common 是为了让「服务间调用」的两端共用同一个 DTO：
 * - skill-user 的 /internal/auth/{userId} 返回它（数据来源 DbPermissionProvider）
 * - skill-service 的 UserAuthClient（Feign）反序列化它，再包装成 RemotePermissionProvider
 *
 * 没有它的话，两边各写一个字段一样的 VO，改字段时必然漏改一边。
 */
@Data
public class AuthInfo {

    /** 用户id */
    private Long userId;

    /** 角色码，如 {"provider"} */
    private Set<String> roleCodes;

    /** 权限码，如 {"skill:publish"} */
    private Set<String> permissionCodes;
}
