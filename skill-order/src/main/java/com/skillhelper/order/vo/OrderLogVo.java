package com.skillhelper.order.vo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName OrderLogVo.java
 */
/**
 * 订单状态流水出参（t_order_log）。
 *
 * 排查「订单怎么变成这个状态的」时直接看这张表：
 * 谁在什么时候把它从几改成几、因为什么（创建/发起支付/支付成功/确认完成…）。
 */
@Data
public class OrderLogVo {

    private Integer beforeStatus;

    private Integer afterStatus;

    private String operateDesc;

    private String operator;

    private LocalDateTime createTime;
}
