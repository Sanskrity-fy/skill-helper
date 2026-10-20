package com.skillhelper.order.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-09-30 15:15
 * @project skill-helper
 * @fileName TOrder.java
 */
@Data
@TableName("t_order")
public class TOrder {
    /*主键id*/
    @TableId(type = IdType.AUTO)
    private Long id;

    /*业务订单号，唯一*/
    private String orderNo;

    /*购买人id*/
    private Long buyerUserId;

    /*服务商id*/
    private Long sellerUserId;

    /*订单总金额*/
    private BigDecimal totalAmount;

    /*实付金额*/
    private BigDecimal payAmount;

    /*状态(0待支付 1已支付 2已完成 3已取消 4已退款)*/
    private Integer orderStatus;

    /*支付时间*/
    private LocalDateTime payTime;

    /*完成时间*/
    private LocalDateTime finishTime;

   /* 取消时间*/
    private LocalDateTime cancelTime;

    /*买家备注*/
    private String remark;

    /*逻辑删除(0 未删除 1 已删除)*/
    private Integer isDeleted;

    /*创建时间*/
    private LocalDateTime createTime;

    /*更新时间*/
    private LocalDateTime updateTime;
}