package com.skillhelper.user.service;

import com.skillhelper.user.dto.TRoleAddDto;
import com.skillhelper.user.dto.TRoleUpdateDto;
import com.skillhelper.user.vo.PageVo;
import com.skillhelper.user.vo.TRoleVo;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-10-08 15:04
 * @project skill-helper
 * @fileName RoleService.java
 */
public interface TRoleService {
    void addRole(TRoleAddDto dto);
    void updateRole(TRoleUpdateDto dto);
    TRoleVo getRoleById(@Param("id") Long id);
    void deleteRole(@Param("id") Long id);
    void recoverRole(@Param("id") Long id);
    PageVo<TRoleVo> getRolePage(Long pageNum, Long pageSize);

    /** 查角色已绑定的权限id列表 */
    List<Long> getPermissionIdsByRoleId(Long roleId);

    /** 覆盖式绑定角色权限（传空列表即清空该角色全部权限） */
    void bindPermissions(Long roleId, List<Long> permissionIds);
}
