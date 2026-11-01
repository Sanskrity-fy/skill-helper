package com.skillhelper.service.enums;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName SkillStatusEnum.java
 */
/**
 * 技能状态机（落在 t_skill_info.status）。
 *
 * 需求要求服务商能看到「待审核 / 审核通过 / 审核驳回 / 已下架」四种状态，
 * 所以从原来自 3 个值扩到 4 个值，并新增一个「驳回」终态。
 *
 * 允许的流转：
 * <pre>
 *   卖家发布 ────────────────> 0 待审核
 *   0 待审核 ─(管理端通过)──> 1 审核通过(上架)
 *   0 待审核 ─(管理端驳回)──> 3 审核驳回   （必须带理由）
 *   1 上架   ─(卖家主动下架)─> 2 已下架
 *   2 已下架 ─(卖家重新提交)─> 0 待审核
 *   3 驳回   ─(卖家改完重提)─> 0 待审核
 *   1/2/3   ─(管理端强制下架)─> 2 已下架
 * </pre>
 *
 * 关键约束：**任何卖家侧路径都不允许把状态直接改成 1（上架）**。
 * 「上架」只能由管理端 skill:audit 产生，否则 update 接口就成了绕过审核的后门。
 *
 * 需求里写的「重新上架」，在这里实现为「重新提交审核」：
 * 卖家点一下 → 回到待审核 → 管理员过一下 → 上架。
 * 之所以不做成「已下架直接上架」，是因为技能下架期间内容可能已经改过，
 * 直接复用旧审核结论等于让审核失效。
 */
public enum SkillStatusEnum {

    /** 待审核：卖家刚发布或改完重提 */
    PENDING(0, "待审核"),

    /** 审核通过（上架）：市场可见、可下单 */
    ON(1, "审核通过"),

    /** 已下架：卖家主动下架或管理端强制下架，市场不可见 */
    OFF(2, "已下架"),

    /** 审核驳回：内容不合规，卖家可见驳回理由，市场不可见 */
    REJECTED(3, "审核驳回");

    private final int code;
    private final String desc;

    SkillStatusEnum(int code, String desc) {
        this.code = code;
        this.desc = desc;
    }

    public int getCode() {
        return code;
    }

    public String getDesc() {
        return desc;
    }

    public static SkillStatusEnum getByCode(Integer code) {
        if (code == null) {
            return null;
        }
        for (SkillStatusEnum e : values()) {
            if (e.code == code) {
                return e;
            }
        }
        return null;
    }

    public static String descOf(Integer code) {
        SkillStatusEnum e = getByCode(code);
        return e == null ? "未知状态(" + code + ")" : e.getDesc();
    }

    /** 只有「审核通过」的技能才进市场 */
    public static int marketVisibleCode() {
        return ON.code;
    }
}
