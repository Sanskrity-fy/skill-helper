package com.skillhelper.user.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.skillhelper.user.entity.TPermission;
import com.skillhelper.user.mapper.TPermissionMapper;
import com.skillhelper.user.service.TPermissionService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TPermissionServiceImpl.java
 */
@Service
public class TPermissionServiceImpl implements TPermissionService {

    @Resource
    private TPermissionMapper permissionMapper;

    @Override
    public List<TPermission> listAll() {
        // TPermission 没有 @TableLogic，逻辑删除需手动过滤
        return permissionMapper.selectList(
                Wrappers.<TPermission>lambdaQuery()
                        .eq(TPermission::getIsDeleted, 0)
                        .orderByAsc(TPermission::getId));
    }
}
