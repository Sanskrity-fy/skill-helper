package com.skillhelper.user.entity;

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
 * @create 2026-09-30 14:46
 * @project skill-helper
 * @fileName TUserAddress.java
 */
@Data
@TableName("t_user_address")
public class TUserAddress {
    /*主键id*/
    @TableId(type = IdType.AUTO)
    private Long id;

    /*用户id*/
    private Long userId;

    /*收件人姓名*/
    private String contactName;

    /*收件人电话*/
    private String contactPhone;

    /*省份*/
    private String province;

    /*城市*/
    private String city;

    /*区/县*/
    private String district;

    /*详细地址*/
    private String detailAddress;

    /*
     * 高德 GCJ-02 经度 / 纬度
     *
     * 为什么地址表要存坐标：订单要算「买卖双方距离」并接高德展示双方位置。
     * 如果只有文本地址，每次算距离都得调高德「地理编码 API」把文本换成坐标，
     * QPS 与费用都吃不消。所以坐标在【保存地址时】解析一次并落库，之后一直复用。
     *
     * 坐标来源：前端用高德 JS API 的地图选点控件，用户点完位置随表单提交；
     * 没传坐标时留空（geoStatus=0），此时距离算不出来 -> 订单里距离为 NULL，
     * 前端显示「距离暂不可用」，绝不因为缺坐标而让下单失败。
     */
    private BigDecimal lng;

    private BigDecimal lat;

    /*坐标解析状态(0待解析1已解析2失败)*/
    private Integer geoStatus;

    /*是否默认地址(0不是默认1是默认地址)*/
    private Integer isDefault;

    /*逻辑删除(0 未删除 1 已删除)*/
    private Integer isDeleted;

    /*创建时间*/
    private LocalDateTime createTime;

    /*更新时间*/
    private LocalDateTime updateTime;
}
