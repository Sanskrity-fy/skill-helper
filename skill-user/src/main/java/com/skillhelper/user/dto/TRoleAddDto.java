package com.skillhelper.user.dto;

import lombok.Data;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-10-08 14:54
 * @project skill-helper
 * @fileName RoleDto.java
 */
@Data
public class TRoleAddDto {
    /*角色名称*/
    private String roleName;

    /*角色编号*/
    private String roleCode;

    /*角色描述*/
    private String description;
}
