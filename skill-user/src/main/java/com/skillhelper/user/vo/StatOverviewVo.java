package com.skillhelper.user.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName StatOverviewVo.java
 */
/**
 * 运营看板大数字（需求：统计用户数、服务商数、技能数、订单数与成交金额）。
 *
 * 【三种数字要分清，混在一起看板就没法用】
 *   totalXxx  截至统计日的**累计快照**（用户总共多少、订单总共多少笔）
 *   newXxx / orderCount / gmv  统计日当天的**增量**（今天新增多少）
 *   增量用于「日报」，累计用于「大盘」，前端要分两块展示。
 *
 * 【missingSources 为什么必须暴露给前端】
 *   某个来源采集失败时，对应字段会是 0（或沿用上一次的值）——
 *   如果前端不知道，就会把 0 当成真实的业务数据展示出来。
 *   有了 missingSources，看板可以显式提示「订单数据未采集」，
 *   让运营知道该去重跑任务，而不是误判「今天没成交」。
 */
@Data
public class StatOverviewVo {

    /** 看板数据截止日期（三个来源里最新的那天，可能为 null 表示还没采过） */
    private String statDate;

    /* ---------------- 累计快照 ---------------- */

    private Integer totalUserCount;
    private Integer totalProviderCount;
    private Integer totalSkillCount;
    private Integer onSaleSkillCount;
    private Integer totalOrderCount;
    private BigDecimal totalGmv;

    /* ---------------- 当日增量 ---------------- */

    private Integer newUserCount;
    private Integer newProviderCount;
    private Integer newSkillCount;
    private Integer orderCount;
    private Integer finishOrderCount;
    private BigDecimal gmv;

    /** 各来源最近一次的采集状态：USER/ORDER/SKILL -> 1成功 2失败 */
    private Map<String, Integer> sourceCollectStatus = new LinkedHashMap<>();

    /** 采集失败的来源，前端据此提示「数据缺失」而不是显示 0 */
    private List<String> missingSources = new ArrayList<>();
}
