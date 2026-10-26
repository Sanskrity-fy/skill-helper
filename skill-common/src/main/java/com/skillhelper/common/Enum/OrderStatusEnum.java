package com.skillhelper.common.Enum;

import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-10-21 14:12
 * @project skill-helper
 * @fileName OrderStatusEnum.java
 */
/**
 * 订单【支付层】状态。
 *
 * 落库方式：直接存枚举名（VARCHAR），例如 {@code PAY_FAIL}，不再存 1~5 的数字码。
 * 好处：
 *   - 直接 {@code WHERE order_status = 'PAID'} 可读，排查线上数据不用查码表；
 *   - 以后插入新状态不会和历史码值语义撞车（数字码最容易出现"3 到底是谁"的问题）；
 *   - 数据库里存的、日志里打的、前端收到的完全一致，三层不用互相翻译。
 * 代价：占用空间略大，对本项目量级可以忽略。
 *
 * 【重要】一单可以包含多个卖家的技能，所以本枚举只描述「钱」的状态，
 * 不描述「某个卖家交付到哪一步」——后者在 {@link FulfillStatusEnum}，
 * 落在 t_order_item.fulfill_status 上。两层关系：
 *
 * <pre>
 *   创建订单            -> WAIT_PAY
 *   发起支付宝支付      -> PAYING      （skill-pay 回调 /internal/order/{no}/paying）
 *   支付成功(MQ/兜底)   -> PAID
 *   支付失败            -> PAY_FAIL    （失败后允许重新发起支付）
 *   手动关闭(未支付)    -> CLOSED       （暂未开放接口，permission 码 order:cancel 已在库里）
 *   所有子单都完成      -> FINISHED    （派生值：只有当每个子单 fulfill_status=FINISHED 才写）
 * </pre>
 *
 * 注意 FINISHED 是「派生状态」而不是「独立动作」：确认完成发生在子单粒度
 * （{@code PUT /order/sub/{subOrderNo}/finish}），父单只在最后一个子单完成时流转。
 */
public enum OrderStatusEnum {

    /** 待支付 */
    WAIT_PAY("待支付"),

    /** 支付中：已向支付宝发起请求，结果未回 */
    PAYING("支付中"),

    /** 已支付：钱到手，等待卖家履约 */
    PAID("已支付"),

    /** 支付失败：允许买家重新发起支付 */
    PAY_FAIL("支付失败"),

    /** 已关闭：未支付即取消（保留给 order:cancel 权限码） */
    CLOSED("已关闭"),

    /** 交易完成：所有子单都已确认完成 */
    FINISHED("交易完成");

    /**
     * 状态描述（仅用于展示）
     */
    private final String desc;

    OrderStatusEnum(String desc) {
        this.desc = desc;
    }

    /**
     * 落库值：就是枚举名本身。
     *
     * 保留 getCode() 这个方法名而不是改成 code()：
     * 全项目原有的调用点都是 getCode()，换类型已经是必改项，
     * 再改方法名只会让 diff 变大、review 更难。
     */
    public String getCode() {
        return name();
    }

    public String getDesc() {
        return desc;
    }

    /**
     * 允许发起/重复发起支付的订单状态：待支付 / 支付中 / 支付失败。
     *
     * 支付失败之后要能重试，所以 PAY_FAIL 也算可支付；
     * 一旦 PAID 就不能再付第二次，否则就是重复扣款。
     */
    public static List<String> payableCodes() {
        return List.of(WAIT_PAY.name(), PAYING.name(), PAY_FAIL.name());
    }

    /**
     * 根据落库值取枚举。传 null 或未知值返回 null，
     * 调用方负责翻译成「未知状态」而不是让整个接口 500。
     */
    public static OrderStatusEnum getByCode(String code) {
        if (code == null || code.isBlank()) {
            return null;
        }
        String normalized = code.trim();
        for (OrderStatusEnum statusEnum : OrderStatusEnum.values()) {
            // 忽略大小写：手工改库时写成 paid 也能认出来
            if (statusEnum.name().equalsIgnoreCase(normalized)) {
                return statusEnum;
            }
        }
        return null;
    }

    /** 安全取描述：未知状态返回 "未知状态(xxx)"，方便前端原样展示 */
    public static String descOf(String code) {
        OrderStatusEnum statusEnum = getByCode(code);
        return statusEnum == null ? "未知状态(" + code + ")" : statusEnum.getDesc();
    }
}
