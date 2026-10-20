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
 * @fileName TOrderItem.java
 */
@Data
@TableName("t_order_item")
public class TOrderItem {
    /*主键id*/
    @TableId(type = IdType.AUTO)
    private Long id;

   /* 订单id*/
    private Long orderId;

    /*订单号*/
    private String orderNo;

    /*技能id*/
    private Long skillId;

    /*技能标题*/
    private String skillTitle;

    /*技能价格*/
    private BigDecimal skillPrice;

    /*数量*/
    private Integer num;

    /*逻辑删除(0 未删除 1 已删除)*/
    private Integer isDeleted;

    /*创建时间*/
    private LocalDateTime createTime;
}