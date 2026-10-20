package com.skillhelper.user.service;

import com.skillhelper.user.entity.TPermission;

import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TPermissionService.java
 */
public interface TPermissionService {

    /** 查询全部可用权限（前端角色授权勾选框用） */
    List<TPermission> listAll();
}
