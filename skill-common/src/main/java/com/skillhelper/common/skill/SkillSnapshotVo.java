package com.skillhelper.common.skill;

import lombok.Data;

import java.math.BigDecimal;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName SkillSnapshotVo.java
 */
/**
 * 技能快照（跨服务 DTO，内部接口专用）。
 *
 * 用途：skill-order 下单时向 skill-service 校验技能状态与价格。
 *
 * 为什么必须由服务端查价：
 * 客户端提交的 price 一律不可信 —— 否则改一个数字就能 1 分钱买走 999 的服务。
 * 下单时以这里的 price 为准，并把它写进 t_order_item 做快照（技能后续调价不影响历史订单）。
 */
@Data
public class SkillSnapshotVo {

    private Long id;

    /** 服务商（卖家）用户 id */
    private Long sellerUserId;

    private String skillTitle;

    private BigDecimal price;

    private String coverImg;

    private Long categoryId;

    /**
     * 类目名称。
     *
     * 【optimize_v2 新增】给 t_order_item 做类目快照用。
     * 下单时把 category_id + category_name 一起写进订单明细，
     * 「按类目统计成交趋势」就变成 order_db 内的单表 SUM ——
     * 否则每次统计都要跨库 JOIN skill_db，而且类目改名后历史数据会跟着漂移。
     */
    private String categoryName;

    /** 状态：0 待审核 1 上架 2 下架 3 审核驳回；下单只允许 1 */
    private Integer status;
}
