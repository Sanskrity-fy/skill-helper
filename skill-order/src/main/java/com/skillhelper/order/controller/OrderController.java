package com.skillhelper.order.controller;

import com.skillhelper.common.result.Result;
import com.skillhelper.order.dto.OrderCreateDto;
import com.skillhelper.order.service.OrderService;
import com.skillhelper.order.vo.OrderVo;
import com.skillhelper.order.vo.PageVo;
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
 * 订单接口（买家端）。
 *
 * 路径必须带 /order 前缀：网关 Path=/order/** 原样转发（不剥前缀），
 * 服务内不写 /order 就匹配不到。
 *
 * 鉴权：不加 @RequiresPermission（客户角色没有权限码），但每个方法都要求登录身份，
 * 买家 id 一律取自 token；订单号 + 买家 id 一起做条件，越权查不到。
 */
@RestController
@RequestMapping("/order")
public class OrderController {

    @Resource
    private OrderService orderService;

    /**
     * 下单：body = { items: [{ skillId, num }], remark? }
     *
     * 价格与卖家由服务端查技能快照得出，前端传什么都不作数；
     * 一次可以多个技能（多明细），但必须属于同一个服务商。
     *
     * @return 订单号
     */
    @PostMapping("/create")
    public Result<String> create(@RequestBody @Valid OrderCreateDto dto) {
        return Result.success(orderService.createOrder(dto));
    }

    /** 我的订单分页：?pageNum&pageSize&status（status 可选，见 OrderStatusEnum） */
    @GetMapping("/page")
    public Result<PageVo<OrderVo>> page(
            @RequestParam(value = "pageNum", required = false) Long pageNum,
            @RequestParam(value = "pageSize", required = false) Long pageSize,
            @RequestParam(value = "status", required = false) Integer status) {
        return Result.success(orderService.getMyOrders(pageNum, pageSize, status));
    }

    /** 订单详情：买家或该单卖家可看，带明细与状态流水 */
    @GetMapping("/{orderNo}")
    public Result<OrderVo> detail(@PathVariable("orderNo") String orderNo) {
        return Result.success(orderService.getMyOrderDetail(orderNo));
    }

    /**
     * 买家确认完成：只有「已支付」状态可用，成功后变成「交易完成」。
     * 用 PUT：会改数据，GET 不可取。
     */
    @PutMapping("/{orderNo}/finish")
    public Result<Void> finish(@PathVariable("orderNo") String orderNo) {
        orderService.finishOrder(orderNo);
        return Result.success();
    }
}
