package com.skillhelper.service.consult;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName ContactRiskChecker.java
 */
/**
 * 咨询消息的站外联系方式风控。
 *
 * 【为什么需要它，而不是只靠前端脱敏】
 * 需求反复强调「联系方式脱敏展示，避免站外交易」。但咨询是自由文本输入框，
 * 用户完全可以自己打一句「加我微信 abc12345」——
 * 这时前端脱敏毫无作用，因为敏感内容不是系统字段，而是用户自己敲的字。
 *
 * 所以风控必须发生在**落库之前**：
 *   1. 命中规则的内容被替换成掩码（138****1234 / 已隐藏），
 *      这样即便对方看到了消息，也拿不到可用的联系方式；
 *   2. 同时把 risk_flag 置 1 留痕，运营事后能查到是谁在往站外引流。
 *
 * 【为什么用正则而不是关键词表】
 * 关键词表（"微信""加我"）误伤率极高，而且换个说法就绕过了。
 * 这里针对的是**可识别的联系方式形态**（11 位手机号、邮箱、QQ/微信 id 的常见写法），
 * 属于"宁可漏一些，也不要大面积误伤正常对话"的取舍。
 *
 * 这是一个「best-effort」的过滤器：它挡住的是随手留联系方式，
 * 而不是有意的对抗性绕过（那需要人审 + 举报机制）。这一点必须说清楚，
 * 免得有人以为上了它就万事大吉。
 */
public final class ContactRiskChecker {

    /**
     * 中国大陆手机号：1 开头 + 3~9 + 9 位数字。
     *
     * 前后加 (?<!\d) / (?!\d) 的边界断言：
     * 不加的话，订单号、技能 id 这类 15 位以上的纯数字会被从中间切出一段当手机号，
     * 于是「订单号 SO20261021143033123」这种正常内容会被误伤打码。
     */
    private static final java.util.regex.Pattern PHONE =
            java.util.regex.Pattern.compile("(?<!\\d)1[3-9]\\d{9}(?!\\d)");

    /** 邮箱 */
    private static final java.util.regex.Pattern EMAIL =
            java.util.regex.Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");

    /**
     * 微信 / QQ 的常见表达：
     *   微信：abc123 / vx: abc123 / wx abc123 / 加V ab12
     *   QQ：12345678 / 扣扣 12345678
     * 只处理「关键词 + 紧邻的 id」这种最高频写法，
     * 不追求覆盖所有说法（覆盖越宽误伤越多）。
     */
    private static final java.util.regex.Pattern SOCIAL =
            java.util.regex.Pattern.compile(
                    "(?i)(微信|weixin|wechat|vx|wx|qq|扣扣|企鹅)\\s*[:：=]?\\s*([A-Za-z0-9_-]{5,20})");

    private ContactRiskChecker() {
    }

    /**
     * 检查并脱敏。
     *
     * @param raw 用户输入的原文
     * @return 脱敏后的文本 + 是否命中风险
     */
    public static Result check(String raw) {
        if (raw == null || raw.isBlank()) {
            return new Result(raw, false);
        }
        String text = raw;
        boolean hit = false;

        // 1. 手机号：保留前 3 后 4，中间打码。
        //    保留首尾是为了让对话还能读通（"我的号是 138****1234" 比 "****" 友好），
        //    同时因为遮掉了中间 4 位，对方无法直接拨打。
        var phoneMatcher = PHONE.matcher(text);
        StringBuilder afterPhone = new StringBuilder();
        while (phoneMatcher.find()) {
            String p = phoneMatcher.group();
            phoneMatcher.appendReplacement(afterPhone, p.substring(0, 3) + "****" + p.substring(7));
            hit = true;
        }
        phoneMatcher.appendTail(afterPhone);
        text = afterPhone.toString();

        // 2. 邮箱：本地部分打码，域名保留（便于判断是不是"自己的常用邮箱"）
        var emailMatcher = EMAIL.matcher(text);
        StringBuilder afterEmail = new StringBuilder();
        while (emailMatcher.find()) {
            emailMatcher.appendReplacement(afterEmail,
                    "<邮箱已隐藏>");
            hit = true;
        }
        emailMatcher.appendTail(afterEmail);
        text = afterEmail.toString();

        // 3. 微信/QQ：关键词保留、id 换成占位符。
        //    连关键词一起打码会让上下文变得不可读，也很难让人意识到"这被拦了"，
        //    所以留「微信：」+「<已隐藏>」，对方一眼就知道系统拦了一个号。
        var socialMatcher = SOCIAL.matcher(text);
        StringBuilder afterSocial = new StringBuilder();
        while (socialMatcher.find()) {
            String keyword = socialMatcher.group(1);
            socialMatcher.appendReplacement(afterSocial,
                    java.util.regex.Matcher.quoteReplacement(keyword + "：<已隐藏>"));
            hit = true;
        }
        socialMatcher.appendTail(afterSocial);
        text = afterSocial.toString();

        return new Result(text, hit);
    }

    /**
     * 检查结果。
     *
     * @param sanitized 脱敏后的文本（没命中时与原文一致）
     * @param hit       是否至少命中一条规则（用于落库 risk_flag 留痕）
     */
    public record Result(String sanitized, boolean hit) {
    }
}
