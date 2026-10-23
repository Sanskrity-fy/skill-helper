package com.skillhelper.pay.mapper;

import com.skillhelper.pay.entity.TPayRecord;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TPayRecordMapper.java
 */
/**
 * 支付流水 Mapper（t_pay_record）。
 *
 * markPaid / markFail 都带「pay_status = 0（待支付）」的条件：
 * 支付宝通知会重复投递，只有第一次能把 0 改成 1，
 * 之后返回 0 行 —— 调用方据此知道「这条已经处理过了」。
 */
@Mapper
public interface TPayRecordMapper {

    int insert(TPayRecord record);

    TPayRecord selectByOutTradeNo(@Param("outTradeNo") String outTradeNo);

    /** 该订单最近一次支付尝试（用户从支付宝返回后按 orderNo 主动查询时用） */
    TPayRecord selectLatestByOrderNo(@Param("orderNo") String orderNo);

    /** 待支付 -> 支付成功；返回 0 表示已经被处理过 */
    int markPaid(@Param("outTradeNo") String outTradeNo,
                 @Param("tradeNo") String tradeNo,
                 @Param("callbackContent") String callbackContent);

    /** 待支付 -> 支付失败 */
    int markFail(@Param("outTradeNo") String outTradeNo,
                 @Param("callbackContent") String callbackContent);

    /** 是否已支付成功（查询时用来判断要不要再发一次 MQ） */
    Long countPaid(@Param("outTradeNo") String outTradeNo);
}
