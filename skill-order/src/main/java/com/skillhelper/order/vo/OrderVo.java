package com.skillhelper.order.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName OrderVo.java
 */
/**
 * 订单出参（父单 = 支付单元）。
 *
 * 结构变化（一单多卖家改造）：
 *   原来是一个平铺的 items，并且带单一 sellerUserId；
 *   现在 sellerUserId 已经没有了，改为按卖家分组：
 *
 *   OrderVo
 *    ├─ orderStatus（父单：钱的状态，枚举名）
 *    ├─ sellerCount（本单几个卖家）
 *    ├─ sellerDistanceM（最近卖家的距离，列表页用）
 *    ├─ buyerAddress（买家收货地址快照）
 *    └─ subOrders[]（每个卖家一份）
 *         ├─ fulfillStatus（子单：履约状态）
 *         ├─ items[]
 *         └─ sellerAddress / distanceM
 *
 * orderStatus 现在是枚举名字符串（如 PAY_FAIL），同时返回 statusDesc，
 * 前端不必自己维护码表（但保留枚举名供条件判断，比数字码可读得多）。
 */
@Data
public class OrderVo {

    private String orderNo;

    /** 买家 id（订单级属性；卖家不再挂在父单上） */
    private Long buyerUserId;

    /** 本单涉及的服务商数量 */
    private Integer sellerCount;

    private BigDecimal totalAmount;

    private BigDecimal payAmount;

    /**
     * 最近的卖家地址到买家地址的直线距离（米），下单时快照。
     * null 表示双方地址缺坐标，前端显示「距离暂不可用」。
     */
    private Integer sellerDistanceM;

    /** 父单支付状态（枚举名）：WAIT_PAY / PAYING / PAID / PAY_FAIL / CLOSED / FINISHED */
    private String orderStatus;

    private String statusDesc;

    private LocalDateTime payTime;

    private LocalDateTime finishTime;

    private LocalDateTime cancelTime;

    private String remark;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    /** 支付宝 subject（列表里也带上，方便直接发起支付） */
    private String subject;

    /** 买家收货地址快照 */
    private OrderAddressVo buyerAddress;

    /** 按卖家拆开的子单 */
    private List<SubOrderVo> subOrders;

    /**
     * 明细平铺版（与 subOrders[].items 内容重复，保留是为了兼容旧前端与导出场景）。
     * 新代码请用 subOrders。
     */
    private List<OrderItemVo> items;

    /** 状态流水：只在详情接口里返回，列表不带（避免一页十几个订单各查一次日志） */
    private List<OrderLogVo> logs;

    /** 当前是否可发起支付（前端据此显隐按钮，真正拦截仍以后端校验为准） */
    private Boolean payable;

    /** 当前是否可确认完成（有任一子单处于可完成状态） */
    private Boolean finishable;
}
