package com.skillhelper.user.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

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

    /*是否默认地址(0不是默认1是默认地址)*/
    private Integer isDefault;

    /*逻辑删除(0 未删除 1 已删除)*/
    private Integer isDeleted;

    /*创建时间*/
    private LocalDateTime createTime;

    /*更新时间*/
    private LocalDateTime updateTime;
}