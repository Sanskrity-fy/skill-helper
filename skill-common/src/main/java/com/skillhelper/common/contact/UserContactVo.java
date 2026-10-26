package com.skillhelper.common.contact;

import lombok.Data;

import java.math.BigDecimal;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName UserContactVo.java
 */
/**
 * 用户联系方式 + 默认地址（跨服务 DTO）。
 *
 * 放在 skill-common 的原因：生产方是 skill-user（/internal/contact），
 * 消费方是 skill-service（技能市场要展示发货人手机号/地址）和 skill-order（下单时快照卖家地址）。
 * 两个服务都不依赖对方模块，只能共享 common 里的 DTO —— 与 AuthInfo 的处理方式一致。
 *
 * 只在内部接口里传，不进网关。
 *
 * 【结构化的必要性】
 *   原来只有一个 addressText（"省 市 区 详细地址" 拼串），展示够用，
 *   但 skill-order 下单时要把它【快照】进 t_order_address，还要算买卖双方距离，
 *   拼串既拆不开也拿不到经纬度。所以这里把地址展开成结构化字段：
 *     - 快照需要逐字段写入；
 *     - 距离计算需要 lng / lat；
 *     - addressText 保留，给「只需展示、不需要结构化」的调用方（技能市场）继续用。
 */
@Data
public class UserContactVo {

    private Long userId;

    private String username;

    /** 手机号（t_user.phone），没填时为 null */
    private String phone;

    /**
     * 默认地址文本：省 市 区 详细地址。
     * 用户没有任何地址时为 null —— 前端要能区分「没设置」和「空串」。
     */
    private String addressText;

    /* ============ 以下为默认地址的结构化字段（无地址时全为 null） ============ */

    /** 地址主键，便于调用方记录「用的是哪一条地址」 */
    private Long addressId;

    private String contactName;

    private String contactPhone;

    private String province;

    private String city;

    private String district;

    private String detailAddress;

    /** 高德 GCJ-02 经度。为 null 表示该地址还没解析坐标，距离算不出来 */
    private BigDecimal lng;

    /** 高德 GCJ-02 纬度 */
    private BigDecimal lat;

    /** 坐标解析状态：0 待解析 / 1 已解析 / 2 解析失败 */
    private Integer geoStatus;
}
