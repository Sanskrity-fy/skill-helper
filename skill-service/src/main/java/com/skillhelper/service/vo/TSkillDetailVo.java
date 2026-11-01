package com.skillhelper.service.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TSkillDetailVo.java
 */
/**
 * 技能详情（需求①③：封面图、服务描述、交付内容、交付周期、单价、
 * 服务商信息（联系方式脱敏）、当前用户是否已收藏）。
 *
 * 【为什么不复用 TSkillMarketVo】
 * 市场列表是「卡片」，字段少、要求快；详情是「整页」，字段多、要带收藏状态和服务商资料。
 * 塞进一个 VO 会让列表每次都多查一堆用不上的字段。
 *
 * 【联系方式脱敏在这里做，不在前端做】
 * sellerPhone 返回的已经是 `138****1234` 这种掩码串。
 * 前端拿到明文再「用 CSS 藏起来」等于没脱敏（F12 一看就有）。
 * 需求「联系方式脱敏展示，避免站外交易」的安全边界必须在服务端。
 *
 * 同理，也不返回卖家的微信/QQ 等任何站外联系方式 ——
 * 需求方要联系服务商只能走站内咨询（/service/consult），这条链路才有留痕与风控。
 */
@Data
public class TSkillDetailVo {

    /*技能id*/
    private Long id;

    /*技能标题*/
    private String skillTitle;

    /*服务描述*/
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

    /*类目id*/
    private Long categoryId;

    /*类目名称*/
    private String categoryName;

    /*状态：只有 1 上架 才对客户可见，其它状态服务端直接拒绝返回*/
    private Integer status;

    /*成交笔数*/
    private Integer salesCount;

    /*综合评分*/
    private BigDecimal ratingAvg;

    /*评价条数*/
    private Integer ratingCount;

    /*收藏数*/
    private Integer favoriteCount;

    /*当前登录用户是否已收藏（未登录/未收藏都是 false）*/
    private Boolean favorited;

    /*服务商id*/
    private Long sellerUserId;

    /*服务商昵称*/
    private String sellerNickname;

    /*服务商头像*/
    private String sellerAvatar;

    /*服务商手机号（已脱敏，如 138****1234）*/
    private String sellerPhoneMasked;

    /*服务商在售技能数（"TA 的全部技能"入口用）*/
    private Integer sellerSkillCount;

    /*服务商综合评分*/
    private BigDecimal sellerRatingAvg;

    /*服务商完成率(%)*/
    private BigDecimal sellerFinishRate;

    /*创建时间*/
    private LocalDateTime createTime;
}
