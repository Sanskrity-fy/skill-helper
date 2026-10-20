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
 * @create 2026-09-30 14:42
 * @project skill-helper
 * @fileName TUserRole.java
 */
@Data
@TableName("t_user_role")
public class TUserRole {
    /*主键id*/
    @TableId(type = IdType.AUTO)
    private Long id;

    /*用户id*/
    private Long userId;

    /*角色id*/
    private Long roleId;

    /*逻辑删除(0正常 1删除)*/
    private Integer isDeleted;

    /*创建时间*/
    private LocalDateTime createTime;
}