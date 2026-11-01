package com.skillhelper.service.entity;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TSellerStat.java
 */
/**
 * 服务商统计（t_seller_stat，主键就是 seller_user_id）。
 *
 * 【为什么不把评分冗余到 user_db 的 t_provider_profile】
 * 评价数据在 skill_db，资料在 user_db。如果评分写 user_db，
 * 每次评价都要「skill_db 写评价 + Feign 调 user_db 更新评分」，
 * 这就是一个分布式事务 —— 本地 @Transactional 管不住，一旦 RPC 失败就永久不一致。
 * 放在 skill_db，评价落库和统计更新在同一个本地事务里，天然强一致。
 *
 * 服务商「简介/擅长领域/案例」这类纯资料继续留在 user_db（t_provider_profile），
 * 因为那是用户域的数据，和技能/订单无关。
 *
 * 【一张表同时服务三个需求】
 *   - 需求②收益统计（按日/月/全部）：income_total + 明细表 SUM
 *   - 需求②综合评分：rating_avg / rating_count
 *   - 需求③管理端看板：order_count / finish_count / finish_rate
 * 这样看板不必每次实时扫订单表。
 */
@Data
public class TSellerStat {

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

    /*更新时间*/
    private LocalDateTime updateTime;
}
