package com.skillhelper.service.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-10-21 10:07
 * @project skill-helper
 * @fileName TSkillInfoVo.java
 */
/**
 * 卖家/管理端看技能时的出参。
 *
 * 【optimize_v2 补齐的两组字段，都直接对应需求】
 *
 * 1. 交付三要素：deliverContent / deliverStandard / deliverCycle。
 *    需求②要求发布时填「交付内容、交付标准、交付周期」，
 *    原来的表只有 skillDesc 一个 text，这几项没地方存。
 *
 * 2. 审核痕迹：rejectReason / auditTime / statusDesc。
 *    需求②要求「驳回技能可查看驳回理由」，需求③要求「审核过程可追溯」。
 *    只给一个 status=3 是没用的，卖家必须能看到理由才知道改什么。
 *
 * statusDesc 由 Service 用 SkillStatusEnum 翻译后填入，
 * 免得前端在每个页面都维护一份状态码→文案的映射表。
 */
@Data
public class TSkillInfoVo {

    /*主键id*/
    private Long id;

    /*服务商用户id*/
    private Long userId;

    /*类目id*/
    private Long categoryId;

    /*技能标题*/
    private String skillTitle;

    /*技能详情描述*/
    private String skillDesc;

    /*交付内容*/
    private String deliverContent;

    /*交付标准*/
    private String deliverStandard;

    /*交付周期(天)*/
    private Integer deliverCycle;

    /*单价*/
    private BigDecimal price;

    /*封面图*/
    private String coverImg;

    /*成交笔数*/
    private Integer salesCount;

    /*综合评分*/
    private BigDecimal ratingAvg;

    /*评价条数*/
    private Integer ratingCount;

    /*收藏数*/
    private Integer favoriteCount;

    /*展示中评价数*/
    private Integer commentCount;

    /*状态：见 SkillStatusEnum（0待审核 1审核通过 2已下架 3审核驳回）*/
    private Integer status;

    /*状态中文描述（Service 翻译，前端直接展示）*/
    private String statusDesc;

    /*驳回理由（status=3 时非空）*/
    private String rejectReason;

    /*最近一次审核时间*/
    private LocalDateTime auditTime;

    /*审核人id*/
    private Long auditUserId;

    /*逻辑删除(0 未删除 1 已删除)*/
    private Integer isDeleted;

    /*创建时间*/
    private LocalDateTime createTime;

    /*更新时间*/
    private LocalDateTime updateTime;
}
