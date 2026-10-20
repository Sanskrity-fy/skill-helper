package com.skillhelper.common.auth;

import java.util.Set;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName PermissionProvider.java
 */
/**
 * 权限数据来源的 SPI。
 *
 * skill-common 不认识任何业务表，所以只定义接口；具体实现由各业务服务提供
 * （目前 skill-user 的 DbPermissionProvider 通过 t_user_role → t_role_permission
 * → t_permission 三张表查，并带 Redis 缓存）。
 *
 * 若某个服务没有提供实现，AuthInterceptor 会记录警告并跳过权限校验，
 * 这样框架可以逐个服务灰度接入，不会因为缺实现就启动失败。
 */
public interface PermissionProvider {

    /** 查询用户拥有的角色码，如 {"customer"}；无角色返回空集合，不要返回 null */
    Set<String> getRoleCodes(Long userId);

    /** 查询用户拥有的权限码，如 {"order:pay"}；无权限返回空集合，不要返回 null */
    Set<String> getPermissionCodes(Long userId);
}
