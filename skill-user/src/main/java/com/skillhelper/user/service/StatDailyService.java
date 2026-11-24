package com.skillhelper.user.service;

import com.skillhelper.user.vo.StatOverviewVo;
import com.skillhelper.user.vo.StatTrendVo;
import com.skillhelper.common.stat.StatCollectResultVo;

import java.time.LocalDate;
import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName StatDailyService.java
 */
/**
 * 日维度统计汇总服务（方案 B 的核心）。
 *
 * 职责边界：
 *   - 「怎么算」不在这里 —— 用户域自己算（本地库），订单域问 skill-order，
 *     技能域问 skill-service；
 *   - 「存到哪、怎么幂等、失败了怎么办」在这里。
 *
 * 失败策略（这是本服务最需要说清楚的一条）：
 *   某个来源采集失败时，**不写 0**，而是只把该来源当天的 collect_status 标成 2 并记下原因。
 *   原因很简单：0 和「没采到」在业务上是两件完全不同的事。
 *   把没采到的订单数写成 0，看板上就会出现「今天一单都没有」，
 *   运营据此做判断会直接出错；而标成 2，看板就能显示「今日订单数据缺失」。
 */
public interface StatDailyService {

    /**
     * 采集某一天的统计并幂等写入。
     *
     * @param statDate 要统计的自然日（不是执行日 —— 凌晨跑任务时统计的是昨天）
     * @return 采集结果（成功/部分失败、写入行数、耗时）
     */
    StatCollectResultVo collect(LocalDate statDate);

    /**
     * 批量补数（重跑历史 / 修数）。
     *
     * 单日失败不影响后续日期继续跑，返回值按日期顺序给出每天的结果，
     * 便于人工核对「哪几天没采到」。
     *
     * @param begin 起始日期（含）
     * @param end   结束日期（含）
     */
    List<StatCollectResultVo> collectRange(LocalDate begin, LocalDate end);

    /**
     * 看板大数字：三个域各自最新一天的累计值 + 当日新增。
     *
     * 每个来源单独取自己最新的一天，而不是统一取全表最大日期 ——
     * 某个来源挂掉几天时，另外两个来源的数据仍然要能正常展示。
     */
    StatOverviewVo overview();

    /**
     * 趋势数据（折线图 / 柱状图）。
     *
     * @param source  USER / ORDER / SKILL
     * @param dimType ALL 或 CATEGORY
     * @param dimId   传 null 表示不限维度；查某个类目时传 category_id
     */
    List<StatTrendVo> trend(String source, String dimType, Long dimId, LocalDate begin, LocalDate end);
}
