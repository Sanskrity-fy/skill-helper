package com.skillhelper.service.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-09-30 15:13
 * @project skill-helper
 * @fileName TSkillInfo.java
 */
@Data
@TableName("t_skill_info")
public class TSkillInfo {
    /*主键id*/
    @TableId(type = IdType.AUTO)
    private Long id;

    /*服务商用户id*/
    private Long userId;

    /*类目id*/
    private Long categoryId;

    /*技能标题*/
    private String skillTitle;

    /*技能详情描述*/
    private String skillDesc;

    /*单价*/
    private BigDecimal price;

    /*封面图*/
    private String coverImg;

    /*状态(0待审核 1上架 2下架)*/
    private Integer status;

    /*逻辑删除(0 未删除 1 已删除)*/
    private Integer isDeleted;

    /*创建时间*/
    private LocalDateTime createTime;

    /*更新时间*/
    private LocalDateTime updateTime;
}