package com.skillhelper.user.vo;

import lombok.Data;

import java.math.BigDecimal;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName StatTrendVo.java
 */
/**
 * 趋势图的一个数据点（ECharts 折线图 / 柱状图的 x 轴与 y 轴）。
 *
 * 【为什么统一成 count + amount 两列，而不是给每个域建一套字段】
 *   三个域的主指标含义完全不同：
 *     USER  -> 当日新增用户数
 *     ORDER -> 当日订单数 + 当日成交额
 *     SKILL -> 当日新增技能数
 *   如果按域建字段，前端要为每个来源写一套取数逻辑；
 *   统一成「数量 + 金额」后，画图的代码只认这两个字段，来源无关。
 *   没有金额概念的域（USER / SKILL）amount 固定 0，前端按需决定要不要画第二条轴。
 *
 * collectStatus：该日期该来源是否采集成功。
 * 折线图遇到 status=2 的点应当断开或用虚线标出，
 * 否则「采集失败」会被画成「掉到 0」，视觉上等同于一次业务暴跌。
 */
@Data
public class StatTrendVo {

    /** 维度id：ALL 维度为 0，CATEGORY 维度为 category_id */
    private Long dimId;

    /** 统计日期 yyyy-MM-dd（ECharts 的 xAxis category） */
    private String statDate;

    /** 主指标数量：USER=新增用户数 / ORDER=订单数 / SKILL=新增技能数 */
    private Integer count;

    /** 主指标金额：仅 ORDER 有值（当日成交额），其余域为 0 */
    private BigDecimal amount;

    /** 该点采集状态：1成功 2失败。失败点不应画成 0 */
    private Integer collectStatus;
}
