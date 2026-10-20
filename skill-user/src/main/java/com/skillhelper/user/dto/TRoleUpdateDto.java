package com.skillhelper.user.dto;

import lombok.Data;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-10-08 14:57
 * @project skill-helper
 * @fileName TRoleUpdateDto.java
 */
@Data
public class TRoleUpdateDto {
    /*主键id*/
    private Long id;

    /*角色名称*/
    private String roleName;

    /*角色编号*/
    private String roleCode;

    /*角色描述*/
    private String description;
}
