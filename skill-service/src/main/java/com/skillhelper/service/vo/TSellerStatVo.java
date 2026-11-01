package com.skillhelper.service.vo;

import lombok.Data;

import java.math.BigDecimal;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TSellerStatVo.java
 */
/**
 * 服务商统计出参（t_seller_stat 的对外视图）。
 *
 * 数据来源是 skill_db.t_seller_stat —— 这张表由「评价提交/屏蔽」在同一事务里维护，
 * 所以这里的分数和技能详情页看到的分数必然一致，不会出现两个页面两个数。
 *
 * 两个使用场景：
 *   1. 服务商主页头部（评分 / 完成率 / 在售技能数）；
 *   2. 服务商自己的收益统计（orderCount / finishCount / finishRate / incomeTotal）。
 *
 * 为什么不在前端拿「当前页评价的平均分」凑一个数：
 * 那只是这一页的均值（第二页会变），而且被屏蔽的评价会算进去，
 * 展示出来的数字和真实综合评分必然对不上 —— 这种"看起来对"的假数据比没有更糟。
 */
@Data
public class TSellerStatVo {

    /*服务商用户id*/
    private Long sellerUserId;

    /*综合评分（只统计 status=1 的展示中评价）*/
    private BigDecimal ratingAvg;

    /*有效评价条数*/
    private Integer ratingCount;

    /*累计订单（子单）数*/
    private Integer orderCount;

    /*已完成子单数*/
    private Integer finishCount;

    /*完成率(%)*/
    private BigDecimal finishRate;

    /*累计收益*/
    private BigDecimal incomeTotal;

    /*在售技能数（实时算，不落库：技能上下架状态变化频繁，统计表里存一份必然过期）*/
    private Integer onSaleSkillCount;
}
