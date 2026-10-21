package com.skillhelper.service.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-10-13 10:21
 * @project skill-helper
 * @fileName TSkillCategoryUpdateDto.java
 */
/**
 * 修改技能类目入参。
 *
 * 与角色不同，这里走「部分更新」：Mapper 的 update 用 <set> + <if> 只改
 * 传了值的字段，前端只想改排序时不必回传整条记录，也不会把没传的字段写成 NULL。
 */
@Data
public class TSkillCategoryUpdateDto {
    /*主键id*/
    @NotNull(message = "类目id不能为空")
    private Long id;

    /*类目名称*/
    private String categoryName;

    /*父类目id：传 0 表示提升为根类目*/
    private Long parentId;

    /*排序*/
    private Integer sort;

    /*状态(0禁用1启用)*/
    private Integer status;
}
