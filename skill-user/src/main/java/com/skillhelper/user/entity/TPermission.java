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
 * @create 2026-09-30 14:44
 * @project skill-helper
 * @fileName TPermission.java
 */
@Data
@TableName("t_permission")
public class TPermission {
    /*主键id*/
    @TableId(type = IdType.AUTO)
    private Long id;

    /*权限名称*/
    private String permName;

    /*权限标识*/
    private String permCode;

    /*类型(菜单/按钮)*/
    private Integer type;

    /*父级id*/
    private Long parentId;

    /*逻辑删除(0正常 1删除)*/
    private Integer isDeleted;

    /*创建时间*/
    private LocalDateTime createTime;

    /*更新时间*/
    private LocalDateTime updateTime;
}