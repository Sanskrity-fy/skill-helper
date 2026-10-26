package com.skillhelper.order.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-01-15 10:00
 * @project skill-helper
 * @fileName SubOrderVo.java
 */
/**
 * 子订单出参（= 一个卖家在一张订单里的那一份）。
 *
 * 为什么需要这一层：一单可以买多个卖家的技能，而履约是各卖家异步独立推进的。
 * 所以「钱的状态」留在父单（OrderVo.orderStatus），
 * 「交付到哪一步」放在子单（fulfillStatus）。
 *
 * 聚合根：{@code (sellerUserId, subOrderNo)}。
 * 子单号格式 {orderNo}-S{n}，同一卖家的多条明细共享一个子单号。
 *
 * 同一个 VO 同时用于：
 *   - 买家看订单详情时的分组展示（OrderVo.subOrders）；
 *   - 卖家侧的「我卖出的」列表（PageVo<SubOrderVo>）。
 */
@Data
public class SubOrderVo {

    /** 子订单号 {orderNo}-S{n} */
    private String subOrderNo;

    private String orderNo;

    private Long sellerUserId;

    /** 本子单金额 = 该卖家所有明细小计之和 */
    private BigDecimal subtotal;

    /** 本子单包含几条明细 */
    private Integer itemCount;

    /** 履约状态（枚举名）：WAIT_ACCEPT / ACCEPTED / DELIVERED / FINISHED / REFUNDED */
    private String fulfillStatus;

    private String fulfillStatusDesc;

    /** 父单支付状态（枚举名）：卖家据此判断「钱到没到、能不能开工」 */
    private String orderStatus;

    private String orderStatusDesc;

    private LocalDateTime createTime;

    /** 卖家服务地址快照（含到买家地址的距离） */
    private OrderAddressVo sellerAddress;

    /** 买家收货地址快照；卖家视角会被模糊化 */
    private OrderAddressVo buyerAddress;

    /** 该卖家地址到买家地址的直线距离（米）；null 表示坐标缺失，不可算 */
    private Integer distanceM;

    /** 本子单的明细 */
    private List<OrderItemVo> items;
}
