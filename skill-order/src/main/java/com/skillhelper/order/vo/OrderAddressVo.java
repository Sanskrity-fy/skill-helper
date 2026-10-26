package com.skillhelper.order.vo;

import lombok.Data;

import java.math.BigDecimal;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-01-15 10:00
 * @project skill-helper
 * @fileName OrderAddressVo.java
 */
/**
 * 订单地址快照出参（对应 t_order_address 一行）。
 *
 * 数据是【下单那一刻的快照】，不是用户地址簿的实时值：
 * 用户之后改地址簿，这里不会变，历史订单可追溯。
 *
 * masked = true 表示这条地址对当前查看者做了模糊化处理。
 * 规则：卖家查看买家收货地址时模糊化（详细地址隐去、坐标只保留到约 1km 精度），
 * 买家看自己的订单永远是完整地址。
 * 这样既满足「卖家能判断配送距离」，又不把买家的精确住址直接暴露出去。
 */
@Data
public class OrderAddressVo {

    /** 1 买家收货地址 / 2 卖家服务地址 */
    private Integer addrType;

    /** 仅卖家地址有值 */
    private Long sellerUserId;

    /** 仅卖家地址有值 */
    private String subOrderNo;

    private String contactName;

    private String contactPhone;

    private String province;

    private String city;

    private String district;

    private String detailAddress;

    /** 经度（GCJ-02）；为 null 表示该地址没坐标，距离不可算 */
    private BigDecimal lng;

    /** 纬度（GCJ-02） */
    private BigDecimal lat;

    /** 该地址到对方地址的距离（米）；仅卖家地址有值，null 表示不可算 */
    private Integer distanceM;

    /** 拼好的展示串：「省 市 区 详细地址」 */
    private String addressText;

    /** 是否已对当前查看者模糊化 */
    private Boolean masked;
}
