package com.skillhelper.order.vo;

import lombok.Data;

import java.math.BigDecimal;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName OrderItemVo.java
 */
/**
 * 订单明细出参（一条 = t_order_item 一行）。
 *
 * skillTitle / skillPrice 是下单当时的快照：
 * 卖家之后改标题或调价，都不会影响已经生成的订单。
 *
 * 【一单多卖家改造】新增 sellerUserId / subOrderNo / fulfillStatus：
 * 明细现在是「子单的一行」，所以前端可以直接按 sellerUserId 或 subOrderNo 分组渲染。
 */
@Data
public class OrderItemVo {

    private Long skillId;

    private String skillTitle;

    private BigDecimal skillPrice;

    private Integer num;

    /** 小计 = skillPrice * num —— 直接读库里的 subtotal，不再每次现算 */
    private BigDecimal subtotal;

    /** 该明细的优惠金额（当前恒为 0，预留给优惠券） */
    private BigDecimal discountAmount;

    /** 服务商id */
    private Long sellerUserId;

    /** 子订单号 */
    private String subOrderNo;

    /** 履约状态（枚举名） */
    private String fulfillStatus;

    private String fulfillStatusDesc;
}
