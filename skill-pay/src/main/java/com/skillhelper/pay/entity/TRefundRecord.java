package com.skillhelper.pay.entity;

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
 * @create 2026-09-30 15:18
 * @project skill-helper
 * @fileName TRefundRecord.java
 */
@Data
@TableName("t_refund_record")
public class TRefundRecord {
    /*主键id*/
    @TableId(type = IdType.AUTO)
    private Long id;

    /*原订单号*/
    private String outTradeNo;

    /*退款单号*/
    private String refundNo;

    /*退款金额*/
    private BigDecimal refundAmount;

    /*退款状态(0退款中 1成功 2失败)*/
    private Integer refundStatus;

    /*退款原因*/
    private String refundReason;

    /*逻辑删除(0 未删除 1 已删除)*/
    private Integer isDeleted;

    /*创建时间*/
    private LocalDateTime createTime;

    /*更新时间*/
    private LocalDateTime updateTime;
}