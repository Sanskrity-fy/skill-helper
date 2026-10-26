package com.skillhelper.user.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TUserAddressUpdateDto.java
 */
/**
 * 修改收货地址入参（部分更新：只改传了值的字段）。
 *
 * 同样没有 userId：归属由 SQL 的 WHERE user_id = #{userId} 保证，
 * 想改别人的地址会「影响 0 行」而不是改成功。
 *
 * 字段不加 @NotBlank，是为了支持「只改门牌号」这种部分更新；
 * 真传了空串会由 Service 拦下（空串会把库里的值洗成空）。
 */
@Data
public class TUserAddressUpdateDto {

    /*主键id*/
    @NotNull(message = "地址id不能为空")
    private Long id;

    /*收件人姓名*/
    @Size(max = 30, message = "收件人姓名不能超过30个字符")
    private String contactName;

    /*收件人电话*/
    @Pattern(regexp = "^1[3-9]\\d{9}$", message = "手机号格式不正确")
    private String contactPhone;

    /*省份*/
    @Size(max = 20, message = "省份不能超过20个字符")
    private String province;

    /*城市*/
    @Size(max = 20, message = "城市不能超过20个字符")
    private String city;

    /*区/县*/
    @Size(max = 20, message = "区/县不能超过20个字符")
    private String district;

    /*详细地址*/
    @Size(max = 255, message = "详细地址不能超过255个字符")
    private String detailAddress;

    /*高德 GCJ-02 坐标：传了就更新，不传则保持库里原值（部分更新语义一致）*/
    @DecimalMin(value = "-180.0", message = "经度范围是 -180 ~ 180")
    @DecimalMax(value = "180.0", message = "经度范围是 -180 ~ 180")
    private BigDecimal lng;

    @DecimalMin(value = "-90.0", message = "纬度范围是 -90 ~ 90")
    @DecimalMax(value = "90.0", message = "纬度范围是 -90 ~ 90")
    private BigDecimal lat;

    /*是否清除坐标：true 时把 lng/lat 置空、geo_status 归 0（用户在编辑页点了「清除坐标」）*/
    private Boolean clearGeo;

    /*是否设为默认(0否1是)，传 1 会把该用户其它地址的默认标记清掉*/
    private Integer isDefault;
}
