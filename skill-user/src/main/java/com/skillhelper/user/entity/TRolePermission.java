package com.skillhelper.user.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TRolePermission.java
 */
/**
 * 角色权限关联（t_role_permission）。
 *
 * 刻意不加 is_deleted / @TableLogic：这是纯关联表，绑定=INSERT、解绑=DELETE。
 * 若加逻辑删除，会与 uk_role_perm 唯一键冲突 —— 软删后再绑定同一组
 * (role_id, perm_id) 会被唯一键挡下。详见 sql/rbac.sql 的说明。
 */
@Data
@TableName("t_role_permission")
public class TRolePermission {

    /*主键id*/
    @TableId(type = IdType.AUTO)
    private Long id;

    /*角色id*/
    private Long roleId;

    /*权限id*/
    private Long permId;

    /*创建时间*/
    private LocalDateTime createTime;
}
