package com.skillhelper.order.entity;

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
 * @create 2026-09-30 15:15
 * @project skill-helper
 * @fileName TOrderItem.java
 */
/**
 * 订单明细（= 子单的一行）。
 *
 * 【一单多卖家改造】新增四个关键字段：
 *
 * 1. seller_user_id：卖家下沉到明细。
 *    这是本次重构的起因——原来它挂在 t_order 上，导致一个订单只能买同一个卖家的技能。
 *
 * 2. sub_order_no：子订单号，格式 {orderNo}-S{n}。
 *    同一个卖家的多条明细共享一个子单号，于是「卖家接单 / 交付 / 完成」
 *    是对一批明细同时生效，聚合根是 (seller_user_id, sub_order_no)。
 *
 * 3. subtotal：小计 = skill_price * num，落库而不是每次现算。
 *    好处：① 四舍五入只发生一次，列表页与详情页不会算出两个数；
 *          ② 将来加优惠/运费时小计与实付必然分叉，必须有落库值；
 *          ③ 对账可直接 SUM(subtotal) 对比 t_order.total_amount。
 *
 * 4. fulfill_status：履约状态，存枚举名（FulfillStatusEnum）。
 *    WAIT_ACCEPT / ACCEPTED / DELIVERED / FINISHED / REFUNDED。
 *    与父单 order_status 分工明确：父单管钱，明细管交付。
 */
@Data
@TableName("t_order_item")
public class TOrderItem {
    /*主键id*/
    @TableId(type = IdType.AUTO)
    private Long id;

    /*订单id*/
    private Long orderId;

    /*订单号（冗余：卖家侧按 seller_user_id 查单时可直接拿到 order_no，不必回查主表）*/
    private String orderNo;

    /*服务商id（明细级：一个订单可以包含多个卖家）*/
    private Long sellerUserId;

    /*子订单号：同一卖家的明细共享一个，格式 {orderNo}-S{n}*/
    private String subOrderNo;

    /*技能id*/
    private Long skillId;

    /**
     * 类目id快照（optimize_v2 新增）。
     *
     * 为什么要快照：类目在 skill_db、订单在 order_db，跨库没法 JOIN；
     * 而且类目改名/禁用后，靠实时 JOIN 算出来的历史统计会跟着漂移 ——
     * 「上个月的『设计』类成交额」不该因为今天把类目改名而变成别的数。
     */
    private Long categoryId;

    /*类目名快照（同上）*/
    private String categoryName;

    /*技能标题（下单时快照，卖家之后改标题不影响历史订单）*/
    private String skillTitle;

    /*技能价格（下单时快照）*/
    private BigDecimal skillPrice;

    /*数量*/
    private Integer num;

    /*小计 = skillPrice * num，落库避免每次重算*/
    private BigDecimal subtotal;

    /*该明细的优惠金额（预留给优惠券，当前恒为 0）*/
    private BigDecimal discountAmount;

    /*履约状态：枚举名，见 FulfillStatusEnum*/
    private String fulfillStatus;

    /*卖家接单时间（optimize_v2 新增，用于「超时未接单」提醒）*/
    private LocalDateTime acceptTime;

    /*卖家交付时间*/
    private LocalDateTime deliverTime;

    /*买家确认收货时间（评价资格以它所在子单的 FINISHED 状态为准）*/
    private LocalDateTime confirmTime;

    /*卖家无法承接的原因*/
    private String rejectReason;

    /*逻辑删除(0 未删除 1 已删除)*/
    private Integer isDeleted;

    /*创建时间*/
    private LocalDateTime createTime;

    /**
     * 更新时间（optimize_v2 新增）。
     *
     * 这是「监控长期未完成的异常订单」的必要条件：
     * 判定条件是「还有推进空间 且 很久没动过」，
     * 没有 update_time 只能拿 create_time 算，会把刚下的单误判成超时。
     * 由数据库 ON UPDATE CURRENT_TIMESTAMP 自动维护。
     */
    private LocalDateTime updateTime;
}
