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
 * 谁在什么时候把它从哪个状态改成哪个状态、因为什么（创建/发起支付/支付成功/确认完成…）。
 *
 * beforeStatus / afterStatus 已改为枚举名字符串（如 PAY_FAIL），
 * 并额外带上各自的描述 —— 流水是给人看的，不该再让人去查码表。
 */
@Data
public class OrderLogVo {

    /** 变更前状态（枚举名）；创建订单时为 null */
    private String beforeStatus;

    private String beforeStatusDesc;

    /** 变更后状态（枚举名） */
    private String afterStatus;

    private String afterStatusDesc;

    private String operateDesc;

    private String operator;

    private LocalDateTime createTime;
}
