package com.skillhelper.service.enums;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName CommentStatusEnum.java
 */
/**
 * 评价状态（落在 t_skill_comment.status）。
 *
 * 为什么屏蔽不用 is_deleted：
 * 需求明确要求「对含违规信息的评价执行删除或屏蔽，删除须填写理由并保留原始记录」。
 * 用 is_deleted 屏蔽的话，原始记录在正常视图里没了、在后台也没了，
 * 既无法向用户解释「你的评价为什么不见了」，也拿不出留痕证据。
 *
 * 所以：
 *   - 屏蔽 = status 改成 2，同时写 hide_reason / hide_by / hide_time；
 *   - is_deleted 只留给「用户自己删」和「数据清理」。
 *
 * 屏蔽后的两个副作用必须一起处理，否则数据自相矛盾：
 *   1. 不再出现在技能详情页与服务商主页（列表 SQL 一律带 status=1）；
 *   2. 不再计入评分（重算 t_skill_info / t_seller_stat 时要过滤 status=1）。
 */
public enum CommentStatusEnum {

    /** 待审核：预留（当前提交即展示，将来接敏感词机审时改默认值即可） */
    PENDING(0, "待审核"),

    /** 正常展示 */
    NORMAL(1, "正常"),

    /** 已屏蔽：不进列表、不计分，但保留原文供管理员查看 */
    HIDDEN(2, "已屏蔽");

    private final int code;
    private final String desc;

    CommentStatusEnum(int code, String desc) {
        this.code = code;
        this.desc = desc;
    }

    public int getCode() {
        return code;
    }

    public String getDesc() {
        return desc;
    }

    public static CommentStatusEnum getByCode(Integer code) {
        if (code == null) {
            return null;
        }
        for (CommentStatusEnum e : values()) {
            if (e.code == code) {
                return e;
            }
        }
        return null;
    }

    public static String descOf(Integer code) {
        CommentStatusEnum e = getByCode(code);
        return e == null ? "未知状态(" + code + ")" : e.getDesc();
    }
}
