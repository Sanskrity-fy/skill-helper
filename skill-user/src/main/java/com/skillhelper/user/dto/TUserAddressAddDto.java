package com.skillhelper.user.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TUserAddressAddDto.java
 */
/**
 * 新增收货地址入参。
 *
 * 刻意【没有】userId 字段：归属一律取自登录身份（UserContext），
 * 允许前端传 userId 等于让人往别人名下塞地址、甚至覆盖别人的默认地址。
 *
 * isDefault 可不传：用户的第一个地址由服务端强制设为默认，
 * 之后的地址不传就是非默认。
 */
@Data
public class TUserAddressAddDto {

    /*收件人姓名*/
    @NotBlank(message = "收件人姓名不能为空")
    @Size(max = 30, message = "收件人姓名不能超过30个字符")
    private String contactName;

    /*收件人电话*/
    @NotBlank(message = "收件人电话不能为空")
    @Pattern(regexp = "^1[3-9]\\d{9}$", message = "手机号格式不正确")
    private String contactPhone;

    /*省份*/
    @NotBlank(message = "省份不能为空")
    @Size(max = 20, message = "省份不能超过20个字符")
    private String province;

    /*城市*/
    @NotBlank(message = "城市不能为空")
    @Size(max = 20, message = "城市不能超过20个字符")
    private String city;

    /*区/县*/
    @NotBlank(message = "区/县不能为空")
    @Size(max = 20, message = "区/县不能超过20个字符")
    private String district;

    /*详细地址*/
    @NotBlank(message = "详细地址不能为空")
    @Size(max = 255, message = "详细地址不能超过255个字符")
    private String detailAddress;

    /*
     * 高德 GCJ-02 坐标，可不传。
     *
     * 前端建议用高德 JS API 的地图选点控件让用户点位置，点完把 lng/lat 一起提交；
     * 这样后端完全不需要调「地理编码 API」，省 QPS 也省费用。
     * 不传则该地址无法参与距离计算（下单时订单里的距离为 null），但不影响下单。
     */
    @DecimalMin(value = "-180.0", message = "经度范围是 -180 ~ 180")
    @DecimalMax(value = "180.0", message = "经度范围是 -180 ~ 180")
    private BigDecimal lng;

    @DecimalMin(value = "-90.0", message = "纬度范围是 -90 ~ 90")
    @DecimalMax(value = "90.0", message = "纬度范围是 -90 ~ 90")
    private BigDecimal lat;

    /*是否设为默认(0否1是)，可不传*/
    private Integer isDefault;
}
