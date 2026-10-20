package com.skillhelper.user.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.skillhelper.user.auth.DbPermissionProvider;
import com.skillhelper.user.dto.TRoleAddDto;
import com.skillhelper.user.dto.TRoleUpdateDto;
import com.skillhelper.user.entity.TRole;
import com.skillhelper.user.entity.TRolePermission;
import com.skillhelper.user.mapper.TRoleMapper;
import com.skillhelper.user.mapper.TRolePermissionMapper;
import com.skillhelper.user.service.TRoleService;
import com.skillhelper.user.vo.PageVo;
import com.skillhelper.user.vo.TRoleVo;
import jakarta.annotation.Resource;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-10-08 15:05
 * @project skill-helper
 * @fileName RoleServiceImpl.java
 */
@Service
public class TRoleServiceImpl implements TRoleService {

    @Resource
    private TRoleMapper roleMapper;
    @Resource
    private TRolePermissionMapper rolePermissionMapper;
    @Resource
    private DbPermissionProvider permissionProvider;

    @Override
    public void addRole(TRoleAddDto dto) {
        TRole tRole = new TRole();
        BeanUtils.copyProperties(dto, tRole);
        tRole.setIsDeleted(0);
        tRole.setCreateTime(LocalDateTime.now());
        tRole.setUpdateTime(LocalDateTime.now());
        roleMapper.insert(tRole);
    }

    @Override
    public void updateRole(TRoleUpdateDto dto) {
        TRole tRole = new TRole();
        BeanUtils.copyProperties(dto, tRole);
        tRole.setUpdateTime(LocalDateTime.now());
        roleMapper.update(tRole);
    }

    @Override
    public TRoleVo getRoleById(Long id) {
        TRole tRole = roleMapper.selectById(id);
        if(tRole == null){
            return null;
        }
        TRoleVo vo = new TRoleVo();
        BeanUtils.copyProperties(tRole, vo);
        return vo;
    }

    @Override
    public void deleteRole(Long id) {
        roleMapper.logicDelete(id);
    }
    @Override
    public void recoverRole(Long id) {
        roleMapper.logicRecover(id);
    }
    @Override
    public PageVo<TRoleVo> getRolePage(Long pageNum, Long pageSize) {
        PageVo<TRoleVo> pageVo = new PageVo<>();
        // 计算偏移量：(当前页码-1)*每页大小
        Long offset = (pageNum - 1) * pageSize;
        List<TRoleVo> list = roleMapper.selectRolePage(offset, pageSize);
        Long total = roleMapper.selectRoleTotal();

        pageVo.setRecords(list);
        pageVo.setTotal(total);
        pageVo.setPageNum(pageNum);
        pageVo.setPageSize(pageSize);
        return pageVo;
    }

    @Override
    public List<Long> getPermissionIdsByRoleId(Long roleId) {
        return rolePermissionMapper.selectList(
                        Wrappers.<TRolePermission>lambdaQuery()
                                .eq(TRolePermission::getRoleId, roleId))
                .stream()
                .map(TRolePermission::getPermId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void bindPermissions(Long roleId, List<Long> permissionIds) {
        // 覆盖式绑定：先物理删除该角色的权限关联再重建。
        // 用物理删除而非软删，因为 t_role_permission 上有 uk_role_perm 唯一键，
        // 软删后重新绑定同一 (role_id, perm_id) 会被唯一键挡下。
        rolePermissionMapper.delete(
                Wrappers.<TRolePermission>lambdaQuery().eq(TRolePermission::getRoleId, roleId));

        if (permissionIds != null) {
            for (Long permId : permissionIds.stream().filter(Objects::nonNull).distinct().toList()) {
                TRolePermission rolePermission = new TRolePermission();
                rolePermission.setRoleId(roleId);
                rolePermission.setPermId(permId);
                rolePermission.setCreateTime(LocalDateTime.now());
                rolePermissionMapper.insert(rolePermission);
            }
        }

        // 该角色下所有用户的权限缓存都要清，否则最长 10 分钟内仍按旧权限放行
        permissionProvider.evictByRole(roleId);
    }
}
