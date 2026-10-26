package com.skillhelper.order.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName OrderCreateDto.java
 */
/**
 * 下单入参。
 *
 * 刻意【没有】价格、金额、卖家 id、buyer id：
 * - 价格由服务端向 skill-service 查技能快照后自己算，客户端传什么都会被忽略；
 * - 买家身份取自 token（UserContext），卖家由每个技能的归属推导；
 * - 【一单多卖家】一次下单可以包含多个卖家的技能，服务端会自动按卖家拆成多个子单
 *   （subOrderNo = {orderNo}-S{n}），不再要求"同一服务商"。
 *
 * 地址只传 addressId，不传地址文本：
 *   服务端按 (当前登录用户, addressId) 向 skill-user 取权威数据做快照。
 *   让客户端提交地址文本等于让客户端自己写订单证据，改个请求体就能伪造收货地址。
 */
@Data
public class OrderCreateDto {

    @NotEmpty(message = "请至少选择一个技能")
    @Valid
    private List<OrderItemDto> items;

    /**
     * 买家选择的收货地址 id（必填）。
     *
     * 必须是当前登录用户自己的地址 —— 服务端会用 (userId, addressId) 一起查，
     * 传别人的 id 只会查不到并报「地址不存在或不属于你」。
     */
    @NotNull(message = "请选择收货地址")
    private Long addressId;

    /*买家备注*/
    @Size(max = 500, message = "备注不能超过500个字符")
    private String remark;

    @Data
    public static class OrderItemDto {

        @NotNull(message = "技能id不能为空")
        private Long skillId;

        @NotNull(message = "购买数量不能为空")
        @Min(value = 1, message = "购买数量至少 1 份")
        @Max(value = 99, message = "单个技能一次最多购买 99 份")
        private Integer num;
    }
}
