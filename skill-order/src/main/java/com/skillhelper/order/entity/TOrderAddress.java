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
 * @create 2026-01-15 10:00
 * @project skill-helper
 * @fileName TOrderAddress.java
 */
/**
 * 订单地址快照（t_order_address）。下单后【只增不改】。
 *
 * 为什么独立成表而不是给 t_order 加列：
 *   - 买家收货地址与卖家服务地址结构完全对称，塞进主表要加 12+ 列；
 *   - 多卖家时，每个卖家一条（addr_type=2），主表根本放不下；
 *   - 独立表让「不可变快照」这个语义更明确，争议时直接拿它当证据。
 *
 * 为什么必须快照而不是只存 address_id：
 *   用户改了地址簿，历史订单不能跟着变。t_user_address 是可变数据，
 *   这里存的是「下单那一刻的样子」。
 *
 * 为什么必须存经纬度：
 *   接高德展示双方位置、判断距离。只存文本地址就得每次调地理编码 API，
 *   QPS 与费用都吃不消；坐标在用户保存地址时解析一次（前端地图选点），
 *   下单时快照过来，之后一直复用。
 *
 * addr_type：1 买家收货地址（一单一条）  2 卖家服务地址（一单一卖家一条）
 * distance_m：仅 addr_type=2 有值，是该卖家地址到买家地址的直线距离（米）。
 */
@Data
@TableName("t_order_address")
public class TOrderAddress {
    /*主键id*/
    @TableId(type = IdType.AUTO)
    private Long id;

    /*订单id*/
    private Long orderId;

    /*订单号*/
    private String orderNo;

    /*地址类型：1买家收货地址 2卖家服务地址*/
    private Integer addrType;

    /*仅 addr_type=2：该地址属于哪个卖家*/
    private Long sellerUserId;

    /*仅 addr_type=2：对应的子订单号*/
    private String subOrderNo;

    /*联系人姓名（买家为收件人，卖家为发货/服务人）*/
    private String contactName;

    /*联系电话*/
    private String contactPhone;

    /*省*/
    private String province;

    /*市*/
    private String city;

    /*区/县*/
    private String district;

    /*详细地址*/
    private String detailAddress;

    /*快照经度（GCJ-02），null 表示该地址没坐标*/
    private BigDecimal lng;

    /*快照纬度（GCJ-02）*/
    private BigDecimal lat;

    /*与买家地址的距离（米）；仅 addr_type=2 有值*/
    private Integer distanceM;

    /*创建时间*/
    private LocalDateTime createTime;
}
