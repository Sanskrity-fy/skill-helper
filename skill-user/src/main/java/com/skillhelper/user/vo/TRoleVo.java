package com.skillhelper.user.vo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-10-08 14:59
 * @project skill-helper
 * @fileName TRoleVo.java
 */
@Data
public class TRoleVo {
    /*主键id*/
    private Long id;

    /*角色名称*/
    private String roleName;

    /*角色编号*/
    private String roleCode;

    /*角色描述*/
    private String description;

    /*逻辑删除(0正常 1删除)*/
    private Integer isDeleted;

    /*创建时间*/
    private LocalDateTime createTime;

    /*更新时间*/
    private LocalDateTime updateTime;
}
