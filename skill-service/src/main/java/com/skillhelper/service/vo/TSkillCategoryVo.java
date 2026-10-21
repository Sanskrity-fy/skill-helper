package com.skillhelper.service.vo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-10-13 10:22
 * @project skill-helper
 * @fileName TSkillCategoryVo.java
 */
/**
 * 技能类目出参。
 *
 * 带上 isDeleted 是刻意的：recover 接口需要能看出某条记录是否已被逻辑删除，
 * 否则前端「已删除列表」没法区分状态（与角色 VO 保持一致）。
 */
@Data
public class TSkillCategoryVo {
    /*主键id*/
    private Long id;

    /*类目名称*/
    private String categoryName;

    /*父类目id*/
    private Long parentId;

    /*排序*/
    private Integer sort;

    /*状态(0禁用1启用)*/
    private Integer status;

    /*逻辑删除(0 未删除 1 已删除)*/
    private Integer isDeleted;

    /*创建时间*/
    private LocalDateTime createTime;

    /*更新时间*/
    private LocalDateTime updateTime;
}
