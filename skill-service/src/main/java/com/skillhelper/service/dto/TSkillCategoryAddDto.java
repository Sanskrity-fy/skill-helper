package com.skillhelper.service.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-10-13 10:20
 * @project skill-helper
 * @fileName TSkillCategoryAddDto.java
 */
/**
 * 新增技能类目入参。
 *
 * parentId / sort / status 都允许不传，由 Service 按约定补默认值
 * （根类目 parentId=0、sort=0、status=1 启用），避免前端漏传就落成 NULL。
 */
@Data
public class TSkillCategoryAddDto {
    /*类目名称*/
    @NotBlank(message = "类目名称不能为空")
    private String categoryName;

    /*父类目id，不传视为根类目(0)*/
    private Long parentId;

    /*排序，不传视为 0*/
    private Integer sort;

    /*状态(0禁用1启用)，不传视为 1*/
    private Integer status;
}
