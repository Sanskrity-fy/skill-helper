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

    /*变更前状态*/
    private Integer beforeStatus;

   /* 变更后状态*/
    private Integer afterStatus;

    /*操作描述*/
    private String operateDesc;

    /*操作人*/
    private String operator;

    /*创建时间*/
    private LocalDateTime createTime;
}