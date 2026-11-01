package com.skillhelper.order.service;

import com.skillhelper.common.mq.PayResultMessage;
import com.skillhelper.common.order.OrderPayInfoVo;
import com.skillhelper.order.dto.OrderCreateDto;
import com.skillhelper.order.vo.OrderVo;
import com.skillhelper.order.vo.PageVo;
import com.skillhelper.order.vo.SubOrderVo;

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
 * 【一单多卖家】状态被拆成两层，各有各的枚举：
 *
 * <pre>
 *   父单（t_order.order_status，管钱）—— OrderStatusEnum
 *     创建       -> WAIT_PAY
 *     发起支付   -> PAYING
 *     MQ 支付成功 -> PAID      （消费端带前置状态条件更新，幂等）
 *     MQ 支付失败 -> PAY_FAIL
 *     所有子单完成 -> FINISHED  （派生状态）
 *
 *   子单（t_order_item.fulfill_status，管交付）—— FulfillStatusEnum
 *     下单            -> WAIT_ACCEPT
 *     卖家接单/交付   -> ACCEPTED / DELIVERED   （权限码已有，接口待开放）
 *     买家确认完成    -> FINISHED
 * </pre>
 *
 * 所有状态更新都用「条件 UPDATE」，影响 0 行即视为状态已变（重复消息/并发），不再覆盖。
 */
public interface OrderService {

    /** 创建订单：价格/卖家/地址一律由服务端查证，返回 orderNo */
    String createOrder(OrderCreateDto dto);

    /** 我的订单分页（买家视角）；status 传枚举名，如 PAID */
    PageVo<OrderVo> getMyOrders(Long pageNum, Long pageSize, String status);

    /** 订单详情：买家可看自己的，卖家可看卖给自己任一明细的订单（买家地址会被模糊化） */
    OrderVo getMyOrderDetail(String orderNo);

    /** 我卖出的子单分页（卖家视角），按 subOrderNo 聚合 */
    PageVo<SubOrderVo> getMySoldSubOrders(Long pageNum, Long pageSize, String fulfillStatus);

    /** 整单确认完成：把该订单下所有未完成的子单一起完成，全部完成后父单流转到 FINISHED */
    void finishOrder(String orderNo);

    /** 单个子单确认完成：多卖家场景下按卖家逐个结单 */
    void finishSubOrder(String subOrderNo);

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

    /**
     * 评价资格校验（内部接口，skill-service 调用）。
     *
     * 【为什么这个判断必须在订单服务做】
     * 评价表在 skill_db，但「能不能评」需要的信息全在 order_db：
     *   - 这个订单的买家是不是当前用户；
     *   - 这个卖家的子单是不是已经 FINISHED（买家确认收货）。
     * skill-service 若自己拼这些条件，就得直连 order_db（跨库禁止），
     * 或者相信前端传的「我已完成」标记（可伪造）。
     *
     * 返回值同时充当**权威快照**：skillId / subOrderNo / orderNo 由这里带出，
     * skill-service 落库时不再采信请求体里的同名字段 ——
     * 否则买家可以把评价挂到没买过的技能或别的服务商头上刷分。
     *
     * @param orderNo      订单号
     * @param buyerUserId  发起评价的人（当前登录用户）
     * @param sellerUserId 想评价的服务商
     */
    com.skillhelper.common.comment.EvaluateCheckVo evaluateCheck(String orderNo,
                                                                 Long buyerUserId,
                                                                 Long sellerUserId);
}
