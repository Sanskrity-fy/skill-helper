package com.skillhelper.user.utils;

import com.skillhelper.user.enums.ContactChannel;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName ContactMask.java
 */

/**
 * 联系方式脱敏。
 *
 * 用途有两个，都很重要：
 *   1. 返回给前端做「已发送至 138****8888」的提示 —— 用户需要确认自己填对了，
 *      但页面上没必要（也不应该）完整显示联系方式；
 *   2. 写日志时不能出现完整手机号/邮箱 —— 日志文件往往被备份、被多人查看，
 *      属于「不小心就泄露一批联系方式」的重灾区。
 *      排查问题只需要能区分「发给了谁」，不需要知道具体是谁。
 */
public final class ContactMask {

    private ContactMask() {
    }

    /** 按通道选择脱敏规则 */
    public static String of(ContactChannel channel, String target) {
        if (target == null || target.isBlank()) {
            return "";
        }
        return channel == ContactChannel.EMAIL ? email(target) : phone(target);
    }

    /** 13812345678 → 138****5678 */
    public static String phone(String phone) {
        if (phone == null || phone.isBlank()) {
            return "";
        }
        String value = phone.trim();
        if (value.length() < 7) {
            return "***";
        }
        return value.substring(0, 3) + "****" + value.substring(value.length() - 4);
    }

    /** zhangsan@qq.com → z***n@qq.com；ab@qq.com → a***@qq.com */
    public static String email(String email) {
        if (email == null || email.isBlank()) {
            return "";
        }
        String value = email.trim();
        int at = value.indexOf('@');
        if (at <= 0) {
            return "***";
        }
        String name = value.substring(0, at);
        String domain = value.substring(at);
        if (name.length() <= 2) {
            return name.charAt(0) + "***" + domain;
        }
        return name.charAt(0) + "***" + name.charAt(name.length() - 1) + domain;
    }
}
