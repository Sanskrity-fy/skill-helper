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
 * @project skill-helper
 * @fileName TSkillAuditLog.java
 */
/**
 * 技能审核流水。
 *
 * 需求：「可按状态查询已上架、已下架、驳回的记录，实现审核过程可追溯」。
 * 光靠 t_skill_info.status 是追溯不了的 —— 它只保留「现在怎样」，
 * 一旦技能被驳回后又改好重提、再次通过，中间那次驳回就彻底消失了。
 *
 * 所以每次状态变化都记一行：谁（operator_id）、做了什么（action）、
 * 从什么状态到什么状态（before/after）、为什么（reason）。
 * 查询侧只要 idx_skill_time 就能拉出某个技能的完整生命周期。
 */
@Data
@TableName("t_skill_audit_log")
public class TSkillAuditLog {
    /*主键id*/
    @TableId(type = IdType.AUTO)
    private Long id;

    /*技能id*/
    private Long skillId;

    /*动作：SUBMIT/APPROVE/REJECT/OFFLINE/ONLINE/RESUBMIT*/
    private String action;

    /*变更前状态（发布时为 null）*/
    private Integer beforeStatus;

    /*变更后状态*/
    private Integer afterStatus;

    /*驳回/下架理由*/
    private String reason;

    /*操作人id（卖家提交时是卖家自己，审核时是管理员）*/
    private Long operatorId;

    /*操作人名称（冗余，避免回溯时还要跨库查用户表）*/
    private String operatorName;

    /*创建时间*/
    private LocalDateTime createTime;
}
