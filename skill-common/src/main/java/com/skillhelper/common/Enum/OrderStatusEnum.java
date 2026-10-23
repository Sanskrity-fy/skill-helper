package com.skillhelper.common.Enum;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-10-21 14:12
 * @project skill-helper
 * @fileName OrderStatusEnum.java
 */
public enum OrderStatusEnum {

    /**
     * 待支付
     */
    WAIT_PAY(1, "待支付"),
    /**
     * 支付中
     */
    PAYING(2, "支付中"),
    /**
     * 已支付
     */
    PAID(3, "已支付"),
    /**
     * 支付失败
     */
    PAY_FAIL(4, "支付失败"),
    /**
     * 交易完成
     */
    TRADE_FINISHED(5, "交易完成");

    /**
     * 状态编码（存数据库）
     */
    private final Integer code;
    /**
     * 状态描述
     */
    private final String desc;

    OrderStatusEnum(Integer code, String desc) {
        this.code = code;
        this.desc = desc;
    }

    public Integer getCode() {
        return code;
    }

    public String getDesc() {
        return desc;
    }

    /**
     * 根据code获取枚举
     */
    public static OrderStatusEnum getByCode(Integer code) {
        if (code == null) {
            return null;
        }
        for (OrderStatusEnum statusEnum : OrderStatusEnum.values()) {
            if (statusEnum.getCode().equals(code)) {
                return statusEnum;
            }
        }
        return null;
    }
}