package com.skillhelper.order.controller;

import com.skillhelper.common.result.Result;
import com.skillhelper.order.dto.OrderCreateDto;
import com.skillhelper.order.service.OrderService;
import com.skillhelper.order.vo.OrderVo;
import com.skillhelper.order.vo.PageVo;
import com.skillhelper.order.vo.SubOrderVo;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName OrderController.java
 */
/**
 * 订单接口（买家端 + 卖家端）。
 *
 * 路径必须带 /order 前缀：网关 Path=/order/** 原样转发（不剥前缀），
 * 服务内不写 /order 就匹配不到。
 *
 * 鉴权：不加 @RequiresPermission（客户角色没有权限码），但每个方法都要求登录身份，
 * 买家 id / 卖家 id 一律取自 token；订单号 + 身份一起做条件，越权查不到。
 *
 * 【一单多卖家改造】接口变化：
 *   - status 参数从数字码改成枚举名（如 PAID）；
 *   - 新增卖家视角的「我卖出的子单」列表：GET /order/seller/page；
 *   - 确认完成拆成两级：整单 PUT /order/{orderNo}/finish（保留原语义）
 *     与单个子单 PUT /order/sub/{subOrderNo}/finish（多卖家时按卖家逐个结单）。
 */
@RestController
@RequestMapping("/order")
public class OrderController {

    @Resource
    private OrderService orderService;

    /**
     * 下单：body = { items: [{ skillId, num }], addressId, remark? }
     *
     * - 价格与卖家由服务端查技能快照得出，前端传什么都不作数；
     * - 一次可以多个技能，且【允许来自不同卖家】，服务端会按卖家自动拆子单；
     * - 地址只传 addressId，服务端按 (当前登录用户, addressId) 取权威数据做快照。
     *
     * @return 订单号
     */
    @PostMapping("/create")
    public Result<String> create(@RequestBody @Valid OrderCreateDto dto) {
        return Result.success(orderService.createOrder(dto));
    }

    /**
     * 我的订单分页（买家视角）。
     *
     * @param status 可选，订单支付状态的枚举名：WAIT_PAY / PAYING / PAID / PAY_FAIL / CLOSED / FINISHED；
     *               写成数字码会直接报「订单状态不合法」，避免拼错被误解成"没有数据"。
     */
    @GetMapping("/page")
    public Result<PageVo<OrderVo>> page(
            @RequestParam(value = "pageNum", required = false) Long pageNum,
            @RequestParam(value = "pageSize", required = false) Long pageSize,
            @RequestParam(value = "status", required = false) String status) {
        return Result.success(orderService.getMyOrders(pageNum, pageSize, status));
    }

    /**
     * 我卖出的子单分页（卖家视角），按子单聚合。
     *
     * @param fulfillStatus 可选，履约状态枚举名：WAIT_ACCEPT / ACCEPTED / DELIVERED / FINISHED / REFUNDED
     */
    @GetMapping("/seller/page")
    public Result<PageVo<SubOrderVo>> sellerPage(
            @RequestParam(value = "pageNum", required = false) Long pageNum,
            @RequestParam(value = "pageSize", required = false) Long pageSize,
            @RequestParam(value = "fulfillStatus", required = false) String fulfillStatus) {
        return Result.success(orderService.getMySoldSubOrders(pageNum, pageSize, fulfillStatus));
    }

    /** 订单详情：买家或该单任一卖家可看，带子单、地址快照、状态流水 */
    @GetMapping("/{orderNo}")
    public Result<OrderVo> detail(@PathVariable("orderNo") String orderNo) {
        return Result.success(orderService.getMyOrderDetail(orderNo));
    }

    /**
     * 买家确认完成（整单）：只有「已支付」状态可用。
     * 会把该订单下所有未完成的子单一起完成，全部完成后父单变成「交易完成」。
     *
     * 用 PUT：会改数据，GET 不可取。
     */
    @PutMapping("/{orderNo}/finish")
    public Result<Void> finish(@PathVariable("orderNo") String orderNo) {
        orderService.finishOrder(orderNo);
        return Result.success();
    }

    /**
     * 买家确认完成（单个子单）：多卖家场景下按卖家逐个结单。
     * 父单只在【所有】子单都完成后才流转到「交易完成」。
     */
    @PutMapping("/sub/{subOrderNo}/finish")
    public Result<Void> finishSubOrder(@PathVariable("subOrderNo") String subOrderNo) {
        orderService.finishSubOrder(subOrderNo);
        return Result.success();
    }
}
