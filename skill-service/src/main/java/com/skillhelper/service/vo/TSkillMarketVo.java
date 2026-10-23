package com.skillhelper.service.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TSkillMarketVo.java
 */
/**
 * 技能市场出参（客户看的那张卡）。
 *
 * 比 TSkillInfoVo 多三样东西：
 * - categoryName：类目名（SQL 里 LEFT JOIN 直接带出，避免前端再查一次类目字典）；
 * - sellerPhone / sellerAddress：卖家的手机号与默认地址，来自 user_db，
 *   由 skill-user 的 /internal/contact 批量返回（不是直连 user_db）。
 *
 * 只有 status = 1（上架）的技能会出现在市场里，待审核/已下架对客户不可见。
 */
@Data
public class TSkillMarketVo {

    /*技能id*/
    private Long id;

    /*技能标题*/
    private String skillTitle;

    /*技能详情描述*/
    private String skillDesc;

    /*单价*/
    private BigDecimal price;

    /*封面图*/
    private String coverImg;

    /*类目id*/
    private Long categoryId;

    /*类目名称（LEFT JOIN t_skill_category）*/
    private String categoryName;

    /*服务商用户id*/
    private Long sellerUserId;

    /*服务商手机号（来自 /internal/contact，可能为 null）*/
    private String sellerPhone;

    /*服务商默认地址（来自 /internal/contact，未设置为 null）*/
    private String sellerAddress;

    /*更新时间：作为"上架时间"的参考展示*/
    private LocalDateTime updateTime;
}
