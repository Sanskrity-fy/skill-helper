package com.skillhelper.user.mapper;

import com.skillhelper.user.entity.TStatDaily;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TStatDailyMapper.java
 */
/**
 * 统计汇总表 Mapper。
 *
 * 全部手写 XML，不用 BaseMapper：
 *   1) t_stat_daily 的主键是自增 id，但业务唯一键是
 *      (stat_date, source_service, dim_type, dim_id)，
 *      「写入」必须是 upsert，BaseMapper 没有这个语义；
 *   2) 趋势查询要按来源动态选指标列，Wrapper 写出来比 XML 更难懂。
 */
@Mapper
public interface TStatDailyMapper {

    /**
     * 幂等写入：唯一键命中就覆盖指标列。
     *
     * 【为什么必须用 ON DUPLICATE KEY UPDATE，而不是「先 SELECT 再 INSERT/UPDATE」】
     *   后者在「任务重跑 / XXL-JOB 超时重试 / 手动补数」并发时会出现两条记录，
     *   而唯一键 uk_date_source_dim 只有一行能插进去 —— 结果是第二条抛异常，
     *   整个任务失败。交给数据库做 upsert，天然免疫并发。
     */
    int upsert(TStatDaily row);

    /**
     * 用户域统计（本地库直接算，不走 Feign）。
     *
     * 返回的 TStatDaily 只填了 4 个用户域字段，其余为 null，
     * 由调用方组装成完整的行再 upsert。
     * 之所以复用实体而不是再建一个 VO：这两件事的字段完全一致，
     * 多一个几乎一样的类只会让「改口径」时需要同步的地方变多。
     *
     * @param begin 当天 00:00:00
     * @param end   次日 00:00:00（不含）
     */
    TStatDaily selectUserStat(@Param("begin") LocalDateTime begin,
                              @Param("end") LocalDateTime end);

    /**
     * 取每个来源最新一天的 ALL 行（看板大数字用）。
     *
     * 判断标准是「该来源的 ALL 行里 stat_date 最大的那一条」。
     * 三个来源的日期可能不一致（比如订单服务挂了只采到 USER/SKILL），
     * 所以不能简单取全表 MAX(stat_date) —— 那样会把某一天缺的数据整体漏掉。
     */
    List<TStatDaily> selectLatestAll();

    /**
     * 趋势查询（折线图 / 柱状图数据源）。
     *
     * @param source   USER / ORDER / SKILL
     * @param dimType  ALL / CATEGORY
     * @param dimId    传 null 表示不限维度（ALL 趋势用），传具体值查某一类目
     * @param begin    起始日期（含）
     * @param end      结束日期（含）
     */
    List<TStatDaily> selectTrend(@Param("source") String source,
                                 @Param("dimType") String dimType,
                                 @Param("dimId") Long dimId,
                                 @Param("begin") LocalDate begin,
                                 @Param("end") LocalDate end);

    /**
     * 标记某来源某天「采集失败」。
     *
     * 只更新 collect_status / fail_reason，**不碰任何指标列**。
     * 这一点是刻意的：重跑失败时，上一次成功采到的数据必须原样保留 ——
     * 把正确的历史数字清成 0 比不更新危险得多（看板上会体现为一次假暴跌）。
     *
     * 如果当天还没有任何记录，则插入一条指标全 0、collect_status=2 的 ALL 行，
     * 作用是「占位并留下失败痕迹」，看板据此显示「数据缺失」而不是 0。
     */
    int markFailed(@Param("statDate") LocalDate statDate,
                   @Param("sourceService") String sourceService,
                   @Param("failReason") String failReason);
}
