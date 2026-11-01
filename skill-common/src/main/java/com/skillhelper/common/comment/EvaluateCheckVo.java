package com.skillhelper.common.comment;

import lombok.Data;

import java.math.BigDecimal;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName EvaluateCheckVo.java
 */
/**
 * 评价资格校验结果（跨服务 DTO）。
 *
 * 生产方是 skill-order（订单在它那儿），消费方是 skill-service（评价表在它那儿）。
 * 评价这件事横跨两个库，所以「这个订单能不能评」必须由订单一侧给出权威结论，
 * 不能让前端传 orderId + sellerUserId 就完事 —— 那等于让客户端自己写证据。
 *
 * 三个关键结论都在这里：
 *   - allowed      ：现在能不能评
 *   - reason       ：不能评的原因（直接给前端展示，不用再翻译一遍）
 *   - 快照字段      ：skillId / subOrderNo / orderNo 一律由订单侧带出，
 *                    skill-service 落库时不再相信请求体里的同名字段。
 *
 * allowed=false 时仍然返回其余字段（尽量带全），方便前端提示「这单还差什么」。
 */
@Data
public class EvaluateCheckVo {

    /** 是否允许评价 */
    private Boolean allowed;

    /** 不允许时的原因说明；allowed=true 时可为 null */
    private String reason;

    /* ============ 以下为落库用的权威快照（allowed=true 时有效） ============ */

    /** 订单主键（t_skill_comment.order_id 存它） */
    private Long orderId;

    /** 业务订单号 */
    private String orderNo;

    /** 买家id（必须等于发起评价的人，服务端会二次核对） */
    private Long buyerUserId;

    /** 服务商id（也被评价人） */
    private Long sellerUserId;

    /** 子单号：同一卖家的多条明细共享一个 */
    private String subOrderNo;

    /** 该子单代表技能的id（评价挂在它上面） */
    private Long skillId;

    /** 技能标题快照，便于评价列表不回查技能表 */
    private String skillTitle;

    /** 技能单价快照 */
    private BigDecimal skillPrice;

    /** 该子单当前的履约状态（FulfillStatusEnum 的枚举名） */
    private String fulfillStatus;

    /** 父单的支付状态（OrderStatusEnum 的枚举名） */
    private String orderStatus;

    /** 该子单包含的技能明细条数：>1 说明一个子单买了多个技能 */
    private Integer itemCount;
}
