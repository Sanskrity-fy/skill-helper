package com.skillhelper.common.Enum;

import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-01-15 10:00
 * @project skill-helper
 * @fileName FulfillStatusEnum.java
 */
/**
 * 订单【履约层】状态，落在 t_order_item.fulfill_status 上。
 *
 * 为什么需要它：一单可以包含多个卖家的技能，而一个订单只有一个 order_status，
 * 无法表达「A 卖家已交付、B 卖家还没接单」。把履约状态下沉到明细（子单）粒度后，
 * 每个卖家各自推进自己的进度，父单只在【所有子单都完成】时流转到 FINISHED。
 *
 * 聚合根：{@code (seller_user_id, sub_order_no)}
 *   —— 同一个卖家的多条明细共享一个 sub_order_no，
 *   所以「一个卖家接单/交付/完成」是对一个子单的一批明细同时生效。
 *
 * 落库同样存枚举名（与 {@link OrderStatusEnum} 保持一致）：
 * {@code WAIT_ACCEPT / ACCEPTED / DELIVERED / FINISHED / REFUNDED}。
 *
 * 状态流转：
 * <pre>
 *   下单成功           -> WAIT_ACCEPT
 *   ACCEPTED           <- 卖家接单（order:accept 权限码已在库里，接口待开放）
 *   DELIVERED          <- 卖家标记已交付（order:deliver，接口待开放）
 *   FINISHED           <- 买家确认完成（当前唯一开放的推进动作）
 *   REFUNDED           <- 退款成功（t_refund_record 尚未落库，预留给下一期）
 * </pre>
 *
 * 注意：WAIT_ACCEPT 是下单初始值，与「是否已付款」无关——
 * 未付款的订单子单也是 WAIT_ACCEPT，但此时卖家看不到它（卖家侧查询只返回 PAID 之后的单）。
 */
public enum FulfillStatusEnum {

    /** 待接单：卖家还没处理 */
    WAIT_ACCEPT("待接单"),

    /** 已接单：卖家已确认接单 */
    ACCEPTED("已接单"),

    /** 已交付：卖家标记完成服务/发货 */
    DELIVERED("已交付"),

    /** 已完成：买家确认完成 */
    FINISHED("已完成"),

    /** 已退款 */
    REFUNDED("已退款");

    private final String desc;

    FulfillStatusEnum(String desc) {
        this.desc = desc;
    }

    /** 落库值：枚举名 */
    public String getCode() {
        return name();
    }

    public String getDesc() {
        return desc;
    }

    /**
     * 允许买家「确认完成」的履约状态：待接单 / 已接单 / 已交付。
     *
     * 语义上买家可以在卖家没点「已交付」时就确认完成（服务类交易常见：
     * 线下做完了，卖家懒得点按钮），所以这三个状态都放行；
     * 已完成和已退款是终态，重复确认必须挡住。
     */
    public static List<String> finishableCodes() {
        return List.of(WAIT_ACCEPT.name(), ACCEPTED.name(), DELIVERED.name());
    }

    public static FulfillStatusEnum getByCode(String code) {
        if (code == null || code.isBlank()) {
            return null;
        }
        String normalized = code.trim();
        for (FulfillStatusEnum statusEnum : FulfillStatusEnum.values()) {
            if (statusEnum.name().equalsIgnoreCase(normalized)) {
                return statusEnum;
            }
        }
        return null;
    }

    public static String descOf(String code) {
        FulfillStatusEnum statusEnum = getByCode(code);
        return statusEnum == null ? "未知状态(" + code + ")" : statusEnum.getDesc();
    }
}
