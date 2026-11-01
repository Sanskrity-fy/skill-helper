package com.skillhelper.common.utils;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName MaskUtil.java
 */
/**
 * 敏感信息脱敏工具。
 *
 * 【为什么脱敏必须在服务端做】
 * 需求反复强调「联系方式脱敏展示，避免站外交易」。常见错误做法是
 * 「后端返回明文 → 前端用 CSS 打码 / 用 * 替换」，这等于没脱敏：
 * 打开 F12 看接口响应就拿到完整号码了。
 * 安全边界只能画在服务端 —— 出网前的 json 里就不该有明文。
 *
 * 这个类被三处使用，所以上提到 skill-common：
 *   - skill-service 技能市场/详情页脱敏卖家手机号；
 *   - skill-order 卖家视角脱敏买家手机号（订单详情里已有类似逻辑，逐步收敛到这里）；
 *   - skill-service 咨询消息发送时脱敏用户自己打出来的手机号/微信号。
 */
public final class MaskUtil {

    private MaskUtil() {
    }

    /**
     * 手机号脱敏：13812341234 -> 138****1234
     *
     * 保留前 3 位和后 4 位：
     * - 前 3 位能让人看出是哪个运营商的号段，方便双方确认「是同一号码」；
     * - 后 4 位便于用户自己核对；
     * - 中间的 4 位是关键识别部分，遮掉之后无法直接拨打。
     *
     * 长度不足 7 位的一律返回全掩码，不做「看起来像手机号」的处理 ——
     * 长度异常的串更可能是乱填的，露出来没有价值只有风险。
     */
    public static String maskPhone(String phone) {
        if (phone == null || phone.isBlank()) {
            return null;
        }
        String s = phone.trim();
        if (s.length() < 7) {
            return "****";
        }
        // 关键边界：长度恰好 7 时，前 3 + 后 4 正好等于全长，
        // 再拼两个星号等于「明文 + 装饰」，反而比不脱敏更危险（看着像脱敏了）。
        // 这种情况退化成「只留首尾各 1 位」。
        if (s.length() <= 7) {
            return s.charAt(0) + repeat('*', s.length() - 2) + s.charAt(s.length() - 1);
        }
        return s.substring(0, 3) + "****" + s.substring(s.length() - 4);
    }

    /**
     * 邮箱脱敏：zhangsan@example.com -> z******n@example.com
     *
     * 需求①支持邮箱注册/登录，邮箱同样属于联系方式。
     * 只保留首尾各 1 个字符 + 完整域名，域名保留是因为
     * 用户需要知道对方是哪个邮箱服务商（判断可信度），单遮掉本地部分即可。
     */
    public static String maskEmail(String email) {
        if (email == null || email.isBlank()) {
            return null;
        }
        String s = email.trim();
        int at = s.indexOf('@');
        if (at <= 0) {
            return "****";
        }
        String local = s.substring(0, at);
        String domain = s.substring(at);
        if (local.length() <= 2) {
            return "*" + domain;
        }
        return local.charAt(0) + repeat('*', local.length() - 2) + local.charAt(local.length() - 1) + domain;
    }

    /**
     * 通用脱敏：保留前 keepHead 位与后 keepTail 位。
     * 用于微信号、QQ 号等长度不定的联系方式。
     */
    public static String maskMiddle(String value, int keepHead, int keepTail) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String s = value.trim();
        int keep = Math.max(keepHead, 0) + Math.max(keepTail, 0);
        if (s.length() <= keep) {
            return repeat('*', s.length());
        }
        return s.substring(0, keepHead)
                + repeat('*', s.length() - keep)
                + s.substring(s.length() - keepTail);
    }

    private static String repeat(char c, int count) {
        if (count <= 0) {
            return "";
        }
        StringBuilder sb = new StringBuilder(count);
        for (int i = 0; i < count; i++) {
            sb.append(c);
        }
        return sb.toString();
    }
}
