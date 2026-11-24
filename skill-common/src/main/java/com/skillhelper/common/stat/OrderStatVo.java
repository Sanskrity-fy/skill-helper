package com.skillhelper.common.stat;

import lombok.Data;

import java.math.BigDecimal;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName OrderStatVo.java
 */
/**
 * 订单域的日统计结果（skill-order 算出来 -> skill-user 汇总落库）。
 *
 * 【口径必须写在代码里，否则以后没人知道 gmv 到底算不算未完成的单】
 *   - ALL 行（dim_id = 0）：
 *       orderCount       当日新建父单数           （t_order.create_time 落在当日）
 *       paidOrderCount   当日支付成功父单数       （t_order.pay_time 落在当日）
 *       finishOrderCount 当日完成子单数           （t_order_item.confirm_time 落在当日且 FINISHED）
 *       gmv              当日完成子单的 subtotal 之和
 *       totalOrderCount  累计父单数（全表未删除）
 *       totalGmv         累计成交额（全表 FINISHED 子单 subtotal 之和）
 *   - CATEGORY 行（dim_id = category_id）：
 *       各项都按「子单」粒度统计，且只统计当日；
 *       paidOrderCount 在类目粒度下没有意义（父单可以跨类目），固定 0；
 *       totalOrderCount / totalGmv 也固定 0 —— 全站累计值已经在 ALL 行里，
 *       类目行再各存一份累计会让「把类目行加起来」和「ALL 行」对不上，是最容易出错的冗余。
 *
 * 【为什么成交额用 confirm_time 而不是 pay_time】
 *   需求要的是「成交金额」，语义是钱真正结清的服务金额。
 *   用 pay_time 会把「付了款但卖家一直没交付」的单也算进成交，和服务商收益口径也对不上
 *   （t_seller_stat.income_total 同样按 FINISHED 算）。两边口径必须一致，否则看板与卖家收益页会互相打架。
 */
@Data
public class OrderStatVo {

    /** 维度类型：ALL / CATEGORY */
    private String dimType;

    /** 维度id：ALL 为 0，CATEGORY 为 category_id */
    private Long dimId;

    /** 当日新建订单数（ALL=父单；CATEGORY=子单） */
    private Integer orderCount;

    /** 当日支付成功订单数（仅 ALL 行有意义） */
    private Integer paidOrderCount;

    /** 当日完成子单数 */
    private Integer finishOrderCount;

    /** 当日成交金额 */
    private BigDecimal gmv;

    /** 累计订单数（仅 ALL 行有意义） */
    private Integer totalOrderCount;

    /** 累计成交金额（仅 ALL 行有意义） */
    private BigDecimal totalGmv;
}
