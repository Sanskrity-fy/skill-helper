package com.skillhelper.common.stat;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName StatSource.java
 */
/**
 * t_stat_daily.source_service 的取值，也是三个统计来源的枚举。
 *
 * 为什么不直接在代码里写字面量 "USER" / "ORDER" / "SKILL"：
 * 这个值同时出现在三个地方 —— 采集端（skill-order / skill-service）、
 * 汇总端（skill-user 的 upsert）、查询端（看板 SQL 的 WHERE）。
 * 任何一处拼错都会变成「数据写进去了但查不出来」，而且不会报错。
 * 收敛成枚举后，写错就是编译错误。
 *
 * 落库存的是 name()（字符串），不是数字码，理由和订单状态一致：
 * 直接 SELECT 出来就能看懂，排查问题不用查码表。
 */
public enum StatSource {

    /** 用户域：新增用户数 / 服务商数。数据源 user_db，由 skill-user 本地直接算，不走 Feign */
    USER,

    /** 订单域：订单数 / 支付数 / 完成数 / GMV。数据源 order_db，由 skill-order 聚合后 Feign 拉取 */
    ORDER,

    /** 技能域：新增技能数 / 在架数 / 累计数。数据源 skill_db，由 skill-service 聚合后 Feign 拉取 */
    SKILL;

    /** 是否为合法取值（定时任务解析参数、看板接口校验用） */
    public static StatSource getByCode(String code) {
        if (code == null || code.isBlank()) {
            return null;
        }
        String normalized = code.trim().toUpperCase();
        for (StatSource source : values()) {
            if (source.name().equals(normalized)) {
                return source;
            }
        }
        return null;
    }
}
