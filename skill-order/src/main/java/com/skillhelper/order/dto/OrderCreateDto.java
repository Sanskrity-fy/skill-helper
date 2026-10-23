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
 * - 买家身份取自 token（UserContext），卖家由技能归属推导；
 * - 允许一次多个明细（一个订单多个 t_order_item），但必须属于同一个卖家，
 *   因为 t_order 只有一列 seller_user_id。
 */
@Data
public class OrderCreateDto {

    @NotEmpty(message = "请至少选择一个技能")
    @Valid
    private List<OrderItemDto> items;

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
