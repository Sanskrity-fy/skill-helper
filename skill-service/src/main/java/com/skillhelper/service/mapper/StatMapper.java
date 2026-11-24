package com.skillhelper.service.mapper;

import com.skillhelper.common.stat.SkillStatVo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName StatMapper.java
 */
/**
 * 技能域统计聚合 Mapper（给 XXL-JOB 统计任务用）。
 *
 * 【为什么这里可以不加时间区间过滤，而订单域必须加】
 *   t_order / t_order_item 会随业务无限增长（一天几十上百单，一年就是几万行），
 *   所以订单统计必须用 create_time 区间把扫描范围压到「当天」。
 *   而 t_skill_info 是「在售商品」性质的慢增长表（本项目量级几百到几千行），
 *   且「上架数」这个指标本身就是快照语义（截至今天一共多少个在架），
 *   用 WHERE 时间过滤根本算不出来。
 *   所以技能域用「全表扫 + 条件聚合（SUM(CASE WHEN ...)）」：
 *   一次扫描同时得到「当日新增」和「当前在架」两个数，比两条带时间条件的 SQL 更省。
 *
 * 时间参数仍然用 begin/end 半开区间（[当天00:00, 次日00:00)），
 * 不写 DATE(create_time) = ?，理由同订单域：列上套函数会让索引失效。
 */
@Mapper
public interface StatMapper {

    /**
     * 全站当日技能统计。
     *
     * @param begin 当天 00:00:00
     * @param end   次日 00:00:00（不含）
     * @return 单行结果，dimType 固定 ALL、dimId 固定 0
     */
    SkillStatVo selectSkillStatAll(@Param("begin") LocalDateTime begin,
                                   @Param("end") LocalDateTime end);

    /**
     * 按类目的当日技能统计。
     *
     * 只返回「至少有一条未删除技能」的类目；
     * 空类目不出现在结果里（没有技能的类目在看板上画出来只会是一条 0 的噪声）。
     */
    List<SkillStatVo> selectSkillStatByCategory(@Param("begin") LocalDateTime begin,
                                                @Param("end") LocalDateTime end);
}
