package com.skillhelper.order.service;

import com.skillhelper.common.mq.PayResultMessage;
import com.skillhelper.common.order.OrderPayInfoVo;
import com.skillhelper.order.dto.OrderCreateDto;
import com.skillhelper.order.vo.OrderVo;
import com.skillhelper.order.vo.PageVo;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName OrderService.java
 */
/**
 * 订单交易。
 *
 * 状态流转全部围绕 skill-common 的 OrderStatusEnum：
 *
 * <pre>
 *   创建       -> 1 待支付
 *   发起支付   -> 2 支付中
 *   MQ 支付成功 -> 3 已支付   （消费端带前置状态条件更新，幂等）
 *   MQ 支付失败 -> 4 支付失败
 *   确认完成   -> 5 交易完成
 * </pre>
 *
 * 所有状态更新都用「条件 UPDATE」，影响 0 行即视为状态已变（重复消息/并发），不再覆盖。
 */
public interface OrderService {

    /** 创建订单：价格/卖家一律由服务端查证，返回 orderNo */
    String createOrder(OrderCreateDto dto);

    /** 我的订单分页（买家视角） */
    PageVo<OrderVo> getMyOrders(Long pageNum, Long pageSize, Integer status);

    /** 订单详情：买家可看自己的，卖家可看卖给自己的 */
    OrderVo getMyOrderDetail(String orderNo);

    /** 确认完成：只有买家本人、且状态为「已支付」时可用 */
    void finishOrder(String orderNo);

    /* ============ 内部接口（skill-pay 调用） ============ */

    /** 支付前查订单：金额、买家、状态（金额以服务端为准） */
    OrderPayInfoVo getPayInfo(String orderNo);

    /** 标记「支付中」：待支付/支付失败 -> 支付中 */
    void markPaying(String orderNo);

    /**
     * 处理支付结果（MQ 消费者入口，也用于 MQ 不可用时的同步兜底）。
     * 幂等：重复投递只会在第一次真正改状态。
     */
    void onPayResult(PayResultMessage message);
}
