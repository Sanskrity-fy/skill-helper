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
 * @fileName TOrder.java
 */
/**
 * 订单主表（父单 = 支付单元）。
 *
 * 【一单多卖家改造】这里发生了三处语义变化：
 *
 * 1. seller_user_id 已删除。
 *    卖家变成明细级属性（t_order_item.seller_user_id），因此「一个订单只能买同一个卖家的技能」
 *    这条限制不再存在；父单只用 seller_count 表达「本单涉及几个服务商」。
 *    buyer_user_id 则【保留】：买家对整个订单唯一且恒定，下沉到明细只会 N 倍冗余。
 *
 * 2. order_status 改为【只描述钱】的状态，且落库存枚举名（VARCHAR）而不是数字码。
 *    取值见 {@link com.skillhelper.common.Enum.OrderStatusEnum}：
 *    WAIT_PAY / PAYING / PAID / PAY_FAIL / CLOSED / FINISHED。
 *    其中 FINISHED 是派生值——只有所有子单都完成才会写。
 *    「某个卖家交付到哪一步」在 t_order_item.fulfill_status 上
 *    （{@link com.skillhelper.common.Enum.FulfillStatusEnum}）。
 *
 * 3. 买卖双方地址【不在这里】，而在 t_order_address 快照表里。
 *    原因：双方结构对称，塞进来要加十几个列；且独立成表后"下单后不可变"这件事更明确。
 */
@Data
@TableName("t_order")
public class TOrder {
    /*主键id*/
    @TableId(type = IdType.AUTO)
    private Long id;

    /*业务订单号，唯一*/
    private String orderNo;

    /*购买人id（订单级属性，不下沉到明细）*/
    private Long buyerUserId;

    /*本单涉及的服务商数量（多卖家下单时 > 1）*/
    private Integer sellerCount;

    /*订单总金额 = 所有明细小计之和*/
    private BigDecimal totalAmount;

    /*实付金额（当前 = 总金额，预留给优惠/运费）*/
    private BigDecimal payAmount;

    /**
     * 最近的卖家地址到买家地址的距离（米），下单时算一次快照。
     * 为 null 表示双方地址缺坐标，距离不可计算 —— 前端显示「距离暂不可用」。
     */
    private Integer sellerDistanceM;

    /**
     * 订单【支付】状态：枚举名，见 OrderStatusEnum。
     * 刻意不加码值注释：注释和枚举各写一份必然漂移（历史上前者写过 0~4、后者是 1~5）。
     */
    private String orderStatus;

    /*支付时间*/
    private LocalDateTime payTime;

    /*完成时间（所有子单完成时写）*/
    private LocalDateTime finishTime;

    /*取消时间*/
    private LocalDateTime cancelTime;

    /*买家备注*/
    private String remark;

    /*逻辑删除(0 未删除 1 已删除)*/
    private Integer isDeleted;

    /*创建时间*/
    private LocalDateTime createTime;

    /*更新时间*/
    private LocalDateTime updateTime;
}
