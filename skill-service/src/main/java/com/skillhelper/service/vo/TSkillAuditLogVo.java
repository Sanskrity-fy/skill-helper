package com.skillhelper.service.vo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TSkillAuditLogVo.java
 */
/**
 * 审核流水出参（需求「实现审核过程可追溯」）。
 *
 * 管理端审核详情页把这个列表按时间正序渲成一个时间轴：
 *   卖家提交 → 驳回（理由：封面含二维码）→ 重新提交 → 通过
 * 只看 t_skill_info.status 是看不到中间那次的。
 */
@Data
public class TSkillAuditLogVo {

    /*流水id*/
    private Long id;

    /*技能id*/
    private Long skillId;

    /*动作：SUBMIT/APPROVE/REJECT/OFFLINE/ONLINE/RESUBMIT*/
    private String action;

    /*动作中文描述，前端直接展示*/
    private String actionDesc;

    /*变更前状态*/
    private Integer beforeStatus;

    /*变更前状态描述*/
    private String beforeStatusDesc;

    /*变更后状态*/
    private Integer afterStatus;

    /*变更后状态描述*/
    private String afterStatusDesc;

    /*驳回/下架理由*/
    private String reason;

    /*操作人id*/
    private Long operatorId;

    /*操作人名称*/
    private String operatorName;

    /*发生时间*/
    private LocalDateTime createTime;
}
