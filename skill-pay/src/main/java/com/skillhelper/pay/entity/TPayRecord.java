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
 * @create 2026-09-30 15:17
 * @project skill-helper
 * @fileName TPayRecord.java
 */
@Data
@TableName("t_pay_record")
public class TPayRecord {
    /*主键id*/
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 我方业务订单号（t_order.order_no）。
     *
     * 为什么单独存一列而不是从 out_trade_no 里截：
     * out_trade_no = orderNo + "_" + 时间戳（一次支付尝试一个），
     * 截字符串能做但不该依赖格式 —— 存一列后「按订单查支付记录」就是一条普通 SQL。
     * DDL 见 sql/add_pay_record_order_no.sql。
     */
    private String orderNo;

    /*我方业务订单号（一次支付尝试一个：orderNo_时间戳）*/
    private String outTradeNo;

    /*支付宝交易号*/
    private String tradeNo;

    /*支付金额*/
    private BigDecimal payAmount;

    /*支付状态(0待支付 1支付成功 2支付失败)*/
    private Integer payStatus;

    /*支付类型(1支付宝沙箱)*/
    private Integer payType;

    /*回调原始报文*/
    private String callbackContent;

    /*逻辑删除(0 未删除 1 已删除)*/
    private Integer isDeleted;

    /*创建时间*/
    private LocalDateTime createTime;

    /*更新时间*/
    private LocalDateTime updateTime;
}