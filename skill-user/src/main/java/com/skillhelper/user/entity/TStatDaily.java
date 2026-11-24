package com.skillhelper.user.entity;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TStatDaily.java
 */
/**
 * 日维度统计汇总行（user_db.t_stat_daily）。
 *
 * 一行 = 一个统计格子：(stat_date, source_service, dim_type, dim_id)。
 * 三个域共用一张表，各自只填自己域的那几列，其余保持 0 ——
 * 好处是看板「读一张表就能出全部大数字」，不用跨三个服务聚合三次。
 *
 * 字段语义与统计口径详见 sql/stat_daily_v3.sql 的建表注释，
 * 以及 OrderStatVo / SkillStatVo 的类注释。改口径时三处要一起改。
 */
@Data
public class TStatDaily {

    private Long id;

    /** 统计日期 */
    private LocalDate statDate;

    /** 数据来源：USER / ORDER / SKILL，取值见 com.skillhelper.common.stat.StatSource */
    private String sourceService;

    /** 维度类型：ALL 全站 / CATEGORY 按类目 */
    private String dimType;

    /** 维度id：ALL 为 0；CATEGORY 为 category_id */
    private Long dimId;

    /* ---------------- 用户域 ---------------- */

    private Integer newUserCount;
    private Integer newProviderCount;
    private Integer totalUserCount;
    private Integer totalProviderCount;

    /* ---------------- 订单域 ---------------- */

    private Integer orderCount;
    private Integer paidOrderCount;
    private Integer finishOrderCount;
    private BigDecimal gmv;
    private Integer totalOrderCount;
    private BigDecimal totalGmv;

    /* ---------------- 技能域 ---------------- */

    private Integer newSkillCount;
    private Integer onSaleSkillCount;
    private Integer totalSkillCount;

    /* ---------------- 采集状态 ---------------- */

    /** 1采集成功 2部分来源失败 */
    private Integer collectStatus;

    /** 采集失败原因（哪个服务、什么错），成功时为空 */
    private String failReason;

    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
