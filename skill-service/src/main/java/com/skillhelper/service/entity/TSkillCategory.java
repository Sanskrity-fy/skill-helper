package com.skillhelper.service.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-09-30 15:11
 * @project skill-helper
 * @fileName TSkillCategory.java
 */
@Data
@TableName("t_skill_category")
public class TSkillCategory {
    /*主键id*/
    @TableId(type = IdType.AUTO)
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