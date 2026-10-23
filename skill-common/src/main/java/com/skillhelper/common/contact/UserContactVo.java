package com.skillhelper.common.contact;

import lombok.Data;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName UserContactVo.java
 */
/**
 * 用户联系方式（跨服务 DTO）。
 *
 * 放在 skill-common 的原因：生产方是 skill-user（/internal/contact），
 * 消费方是 skill-service（技能市场要展示发货人手机号/地址）和 skill-order（订单展示卖家联系方式）。
 * 两个服务都不依赖对方模块，只能共享 common 里的 DTO —— 与 AuthInfo 的处理方式一致。
 *
 * 只在内部接口里传，不进网关。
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
}
