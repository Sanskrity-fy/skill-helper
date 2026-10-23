package com.skillhelper.user.controller;

import com.skillhelper.common.auth.RequiresPermission;
import com.skillhelper.common.result.Result;
import com.skillhelper.user.dto.TRoleAddDto;
import com.skillhelper.user.dto.TRoleUpdateDto;
import com.skillhelper.user.service.TRoleService;
import com.skillhelper.user.vo.PageVo;
import com.skillhelper.user.vo.TRoleVo;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.*;
import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-10-09 15:50
 * @project skill-helper
 * @fileName RoleController.java
 */
/**
 * 角色接口 —— 整类都是管理端功能。
 *
 * 用类级 @RequiresPermission("role:manage")：本类每个方法的方法级注解优先，
 * 没有方法级注解时统一用类级，避免逐个方法漏标。
 *
 * 其中 PUT /role/{roleId}/permissions 能改写任意角色的权限集合
 * （等于能给角色授予 user:manage 之类的高危权限），必须守住。
 */
@RestController
@RequestMapping("/role")
@RequiresPermission("role:manage")
public class TRoleController {

    @Resource
    private TRoleService tRoleService;

    /**
     * 新增角色
     */
    @PostMapping("/add")
    public Result<Void> addRole(@RequestBody TRoleAddDto dto) {
        tRoleService.addRole(dto);
        return Result.success();
    }

    /**
     * 修改角色
     */
    @PutMapping("/update")
    public Result<Void> updateRole(@RequestBody TRoleUpdateDto dto) {
        tRoleService.updateRole(dto);
        return Result.success();
    }

    /**
     * 根据id查询角色
     */
    @GetMapping("/{id}")
    public Result<TRoleVo> getRoleById(@PathVariable("id") Long id) {
        TRoleVo roleVo = tRoleService.getRoleById(id);
        return Result.success(roleVo);
    }
    /**
     * 逻辑删除角色
     */
    @DeleteMapping("/{id}")
    public Result<Void> deleteRole(@PathVariable("id") Long id) {
        tRoleService.deleteRole(id);
        return Result.success();
    }
    /**
     * 逻辑恢复角色
     *
     * 用 PUT 而不是 GET：这个接口会改数据，GET 会被浏览器预取/爬虫/误点链接触发。
     */
    @PutMapping("/recover/{id}")
    public Result<Void> recoverRole(@PathVariable("id") Long id) {
        tRoleService.recoverRole(id);
        return Result.success();
    }
    /**
     * 分页查询角色列表
     * @param pageNum 当前页码
     * @param pageSize 每页条数
     * @return
     */
    @GetMapping("/page")
    public Result<PageVo<TRoleVo>> getRolePage(@RequestParam("pageNum") Long pageNum,
                                               @RequestParam("pageSize") Long pageSize){
        PageVo<TRoleVo> pageVo = tRoleService.getRolePage(pageNum, pageSize);
        return Result.success(pageVo);
    }

    /**
     * 查询角色已绑定的权限id（前端权限勾选框回显用）
     */
    @GetMapping("/{roleId}/permissions")
    public Result<List<Long>> getRolePermissions(@PathVariable("roleId") Long roleId) {
        return Result.success(tRoleService.getPermissionIdsByRoleId(roleId));
    }

    /**
     * 覆盖式绑定角色权限：body 传权限id数组，传 [] 即清空该角色全部权限。
     * 权限id从 GET /permission/list 获取。
     */
    @PutMapping("/{roleId}/permissions")
    public Result<Void> bindRolePermissions(@PathVariable("roleId") Long roleId,
                                            @RequestBody List<Long> permissionIds) {
        tRoleService.bindPermissions(roleId, permissionIds);
        return Result.success();
    }
}
