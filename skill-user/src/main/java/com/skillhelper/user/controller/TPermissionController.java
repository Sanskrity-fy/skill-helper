package com.skillhelper.user.controller;

import com.skillhelper.common.auth.RequiresPermission;
import com.skillhelper.common.result.Result;
import com.skillhelper.user.entity.TPermission;
import com.skillhelper.user.service.TPermissionService;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TPermissionController.java
 */
/**
 * 权限字典接口（管理端）。
 *
 * 普通用户不需要它 —— 登录响应里的 permissions 字段已经带上自己拥有的权限码了。
 * 这个接口只是给「角色授权」界面列出全部可选权限，所以归 role:manage 管。
 */
@RestController
@RequestMapping("/permission")
@RequiresPermission("role:manage")
public class TPermissionController {

    @Resource
    private TPermissionService permissionService;

    /** 全部权限列表（前端给角色勾选权限时用） */
    @GetMapping("/list")
    public Result<List<TPermission>> list() {
        return Result.success(permissionService.listAll());
    }
}
