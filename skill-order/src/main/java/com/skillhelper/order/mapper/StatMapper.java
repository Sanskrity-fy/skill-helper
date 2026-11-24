package com.skillhelper.order.mapper;

import com.skillhelper.common.stat.OrderStatVo;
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
 * 订单域统计聚合 Mapper（给 XXL-JOB 统计任务用）。
 *
 * 【时间条件为什么是 begin/end 而不是 DATE(create_time) = ?】
 *   WHERE DATE(create_time) = '2026-11-14'
 * 这种写法在列上套了函数，MySQL 无法用 create_time 上的索引，
 * 每天要全表扫一遍 t_order 和 t_order_item，数据量一大统计任务就会拖到影响业务。
 *   WHERE create_time >= begin AND create_time < end
 * 是「半开区间」写法：能用索引做范围扫描，且天然规避了 23:59:59.999 的边界丢数据问题。
 * 传进来的是 [当天 00:00, 次日 00:00) 两个 LocalDateTime。
 *
 * 【为什么不用一条 SQL 同时算 ALL 和 CATEGORY】
 *   ALL 行的父单数为需要扫 t_order，CATEGORY 行按子单分组需要扫 t_order_item，
 *   两者的 GROUP BY 粒度不同，硬塞进一条 SQL 只能靠复杂子查询，可读性和执行计划都会变差。
 *   拆成两条各自走最合适的索引，比一条「聪明」的 SQL 更好维护。
 */
@Mapper
public interface StatMapper {

    /**
     * 全站当日统计（含累计值）。
     *
     * @param begin 当天 00:00:00
     * @param end   次日 00:00:00（不含）
     * @return 单行结果，dimType 固定 ALL、dimId 固定 0；查不到数据时各计数为 0
     */
    OrderStatVo selectOrderStatAll(@Param("begin") LocalDateTime begin,
                                   @Param("end") LocalDateTime end);

    /**
     * 按类目的当日统计（仅当日增量，累计值固定 0，理由见 OrderStatVo 类注释）。
     *
     * 类目来源是 t_order_item.category_id —— 这是下单时打进去的快照，
     * 不 JOIN skill_db（跨库），所以类目被改名/禁用都不会影响历史统计。
     */
    List<OrderStatVo> selectOrderStatByCategory(@Param("begin") LocalDateTime begin,
                                                @Param("end") LocalDateTime end);
}
