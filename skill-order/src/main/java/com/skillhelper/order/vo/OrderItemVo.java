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
 */
@Data
public class OrderItemVo {

    private Long skillId;

    private String skillTitle;

    private BigDecimal skillPrice;

    private Integer num;

    /** 小计 = skillPrice * num（服务端算好，前端别再算一遍） */
    private BigDecimal subtotal;
}
