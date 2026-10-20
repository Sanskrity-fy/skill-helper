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
 * @fileName TOrderPdfRecord.java
 */
@Data
@TableName("t_order_pdf_record")
public class TOrderPdfRecord {
    /*主键id*/
    @TableId(type = IdType.AUTO)
    private Long id;

    /*订单id*/
    private Long orderId;

    /*订单号*/
    private String orderNo;

    /*pdf文件访问地址*/
    private String pdfUrl;

    /*状态(0待生成 1生成成功 2生成失败)*/
    private Integer generateStatus;

    /*失败原因*/
    private String failReason;

    /*逻辑删除(0 未删除 1 已删除)*/
    private Integer isDeleted;

    /*创建时间*/
    private LocalDateTime createTime;

    /*更新时间*/
    private LocalDateTime updateTime;
}