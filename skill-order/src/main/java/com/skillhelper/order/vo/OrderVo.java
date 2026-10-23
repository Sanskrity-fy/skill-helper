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
 * 订单出参。
 *
 * orderStatus 的取值来自 skill-common 的 OrderStatusEnum：
 * 1 待支付 / 2 支付中 / 3 已支付 / 4 支付失败 / 5 交易完成。
 * 同时返回 statusDesc，前端不必自己维护一份码表（但仍然保留码值供条件判断）。
 */
@Data
public class OrderVo {

    private String orderNo;

    private Long buyerUserId;

    private Long sellerUserId;

    private BigDecimal totalAmount;

    private BigDecimal payAmount;

    private Integer orderStatus;

    private String statusDesc;

    private LocalDateTime payTime;

    private LocalDateTime finishTime;

    private LocalDateTime cancelTime;

    private String remark;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    /** 支付宝 subject（列表里也带上，方便直接发起支付） */
    private String subject;

    /** 明细（一个订单可以有多个） */
    private List<OrderItemVo> items;

    /** 状态流水：只在详情接口里返回，列表不带（避免一页十几个订单各查一次日志） */
    private List<OrderLogVo> logs;
}
