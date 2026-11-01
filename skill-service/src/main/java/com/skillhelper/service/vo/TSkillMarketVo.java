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
 * 比 TSkillInfoVo 多这些东西：
 * - categoryName：类目名（SQL 里 LEFT JOIN 直接带出，避免前端再查一次类目字典）；
 * - salesCount / ratingAvg / ratingCount：卡片上要展示「已售 12 笔 · 4.8 分」，
 *   这两个值直接取自 t_skill_info 的冗余列，不聚合评价表；
 * - deliverCycle：卡片上「3 天交付」，让买家一眼能比较；
 * - sellerPhone / sellerAddress：卖家的手机号与默认地址，来自 user_db，
 *   由 skill-user 的 /internal/contact 批量返回（不是直连 user_db）。
 *
 * 只有 status = 1（上架）**且类目处于启用状态**的技能会出现在市场里。
 * 类目禁用这条是 optimize_v2 补上的：需求明确要求「禁用类目…已有技能保留但停止展示」。
 *
 * 【sellerPhone 的脱敏位置】
 * 这个字段由 SQL 原样带出，Service 在 fillSellerContact 里统一打码后才返回前端。
 * 绝不返回明文 —— 需求「联系方式脱敏展示，避免站外交易」是服务端的安全边界。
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

    /*交付周期(天)*/
    private Integer deliverCycle;

    /*成交笔数*/
    private Integer salesCount;

    /*综合评分*/
    private BigDecimal ratingAvg;

    /*评价条数*/
    private Integer ratingCount;

    /*类目id*/
    private Long categoryId;

    /*类目名称（LEFT JOIN t_skill_category）*/
    private String categoryName;

    /*服务商用户id*/
    private Long sellerUserId;

    /*服务商昵称（来自 /internal/profile）*/
    private String sellerNickname;

    /*服务商头像 url（来自 /internal/profile，未设置时为 null）*/
    private String sellerAvatar;

    /*服务商手机号（已脱敏，如 138****1234；可能为 null）*/
    private String sellerPhone;

    /*服务商默认地址（来自 /internal/contact，未设置为 null）*/
    private String sellerAddress;

    /*更新时间：作为"上架时间"的参考展示*/
    private LocalDateTime updateTime;
}
