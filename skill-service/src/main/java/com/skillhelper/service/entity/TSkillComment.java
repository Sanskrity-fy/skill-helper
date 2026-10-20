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
 * @create 2026-09-30 15:14
 * @project skill-helper
 * @fileName TSkillComment.java
 */
@Data
@TableName("t_skill_comment")
public class TSkillComment {
    /*主键id*/
    @TableId(type = IdType.AUTO)
    private Long id;

    /*技能id*/
    private Long skillId;

    /*关联订单id*/
    private Long orderId;

    /*评价人*/
    private Long fromUserId;

    /*评分1‑5*/
    private Integer score;

    /*评价内容*/
    private String commentContent;

    /*逻辑删除(0 未删除 1 已删除)*/
    private Integer isDeleted;

    /*创建时间*/
    private LocalDateTime createTime;
}