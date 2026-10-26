package com.skillhelper.order.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-09-30 15:16
 * @project skill-helper
 * @fileName TOrderLog.java
 */
/**
 * 订单状态流水（审计证据）。
 *
 * beforeStatus / afterStatus 由 Integer 改成 String：
 * 与 t_order.order_status 一致，落库存枚举名（如 PAY_FAIL）而不是数字码。
 * 流水表是「半年后还得看得懂」的表，存 4 谁也不知道是支付失败还是已关闭。
 */
@Data
@TableName("t_order_log")
public class TOrderLog {
    /*主键id*/
    @TableId(type = IdType.AUTO)
    private Long id;

    /*订单id*/
    private Long orderId;

    /*订单号*/
    private String orderNo;

    /*变更前状态（枚举名，创建订单时为 null 表示"无前置状态"）*/
    private String beforeStatus;

    /*变更后状态（枚举名）*/
    private String afterStatus;

    /*操作描述*/
    private String operateDesc;

    /*操作人（用户 id 或 "alipay-mq" 这类来源标识）*/
    private String operator;

    /*创建时间*/
    private LocalDateTime createTime;
}
