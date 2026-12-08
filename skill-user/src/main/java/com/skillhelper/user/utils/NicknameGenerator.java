package com.skillhelper.user.utils;

import java.security.SecureRandom;
import java.util.function.Predicate;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName NicknameGenerator.java
 */

/**
 * 默认昵称生成器。
 *
 * =====================================================================================
 * 生成规则（一句话）：形容词 + 「的」 + 意象名词 + 3 位随机数字
 * =====================================================================================
 * 例：靠谱的鲸鱼527、安静的青柠043、认真的星轨815
 *
 * 为什么是这种结构，而不是纯随机字符串（比如 u_8f3a2c）：
 *   1. 昵称会出现在站内咨询、评价列表、技能卡片上，是给人看的，
 *      一串十六进制没人愿意在聊天框里看到「u_8f3a2c：你好」；
 *   2. 「形容词 + 名词」有画面感、易读易记，也便于用户自己二次修改成更像自己的名字；
 *   3. 末尾数字用来解决重名 —— 两块词表各几十个词，组合数有限，
 *      没有数字位的话几千个用户必然大面积撞名。
 *
 * 词表怎么选的（不是随手凑的）：
 *   - 只用**积极或中性**的形容词：昵称是系统替用户起的，不能莫名其妙给人安一个
 *     「暴躁的」「懒惰的」这类标签；
 *   - 名词只用自然物 / 动物 / 日常器物：不涉及宗教、地域、职业、身体部位，
 *     避免任何一群人被冒犯的可能；
 *   - 全部是常用字，不用生僻字（昵称要能被念出来、能被搜到）；
 *   - 刻意避开「管理员」「客服」「官方」这类可能与职务混淆的词。
 *
 * 组合量：形容词 24 × 名词 28 × 数字 1000 = 67.2 万种。
 *   对毕设规模（几百用户）碰撞概率可以忽略；即便如此，生成时仍会与库内已有昵称比对，
 *   重复就重试（见 {@link #generate(Predicate)}）。
 *
 * 唯一性策略：
 *   昵称**不加数据库唯一索引**。原因是它会出现在「编辑资料」里允许用户自己改，
 *   一旦撞上唯一索引，用户改昵称会收到一句「数据已存在」的莫名报错。
 *   昵称不承担身份识别职责（身份靠 id / username），允许重名是可接受的；
 *   这里只保证「系统自动生成的昵称尽量不与现有重复」。
 */
public final class NicknameGenerator {

    /** 形容词：24 个，全部 2 个汉字，积极或中性 */
    private static final String[] ADJECTIVES = {
            "靠谱", "安静", "认真", "乐观", "沉稳", "爽朗",
            "温和", "果断", "细心", "从容", "明亮", "轻快",
            "清爽", "自在", "坦率", "踏实", "灵动", "悠远",
            "清亮", "温柔", "迅捷", "敏捷", "谦虚", "好奇"
    };

    /** 意象名词：28 个，2~3 个汉字，自然物 / 动物 / 日用品 */
    private static final String[] NOUNS = {
            "鲸鱼", "松鼠", "海豚", "猫头鹰", "刺猬", "白鹤", "麋鹿", "熊猫",
            "企鹅", "河马", "考拉", "水獭", "山雀", "银鸥", "蒲公英", "向日葵",
            "铃兰", "青柠", "山竹", "椰壳", "石板", "灯芯", "铜铃", "竹笛",
            "陶罐", "罗盘", "纸鸢", "星轨"
    };

    /** 数字位：默认 3 位（000~999） */
    private static final int DIGITS = 3;

    /** 重试上限：先用 3 位数字试 8 次，再升到 4 位试 4 次，最后用长随机数兜底 */
    private static final int SHORT_ATTEMPTS = 8;
    private static final int LONG_ATTEMPTS = 4;

    /**
     * 用密码学安全随机源。
     * 昵称不像验证码那样是凭证，理论上 Random 也够；但 SecureRandom 的代价可以忽略，
     * 而且能避免「同一毫秒注册的一批用户拿到完全相同序列」这种小概率丑事。
     */
    private static final SecureRandom RANDOM = new SecureRandom();

    private NicknameGenerator() {
    }

    /**
     * 生成一个不重复的昵称。
     *
     * @param exists 判断昵称是否已被占用的断言（通常是查库）。传 {@code n -> false}
     *               表示不做去重（仅用于自测/演示）。
     */
    public static String generate(Predicate<String> exists) {
        Predicate<String> checker = exists == null ? n -> false : exists;

        // 第一轮：3 位数字（覆盖绝大多数情况）
        for (int i = 0; i < SHORT_ATTEMPTS; i++) {
            String candidate = compose(randomDigits(DIGITS));
            if (!checker.test(candidate)) {
                return candidate;
            }
        }

        // 第二轮：4 位数字。词表组合撞车了，就多给一位数字把空间放大 10 倍
        for (int i = 0; i < LONG_ATTEMPTS; i++) {
            String candidate = compose(randomDigits(DIGITS + 1));
            if (!checker.test(candidate)) {
                return candidate;
            }
        }

        /*
         * 兜底：6 位数字。
         * 走到这里说明前面的尝试全部撞车 —— 正常情况几乎不可能发生
         * （那意味着库里已经有几十万个昵称，且恰好把候选都占了）。
         * 与其抛异常让用户注册失败，不如给一个几乎不可能重复的名字：
         * 昵称不唯一也不影响业务，但注册失败会直接影响用户体验。
         */
        return compose(randomDigits(6));
    }

    /** 只生成不查重（供测试与文档示例使用） */
    public static String preview() {
        return compose(randomDigits(DIGITS));
    }

    // ------------------------------------------------------------------
    // 内部
    // ------------------------------------------------------------------

    private static String compose(String digits) {
        String adjective = ADJECTIVES[RANDOM.nextInt(ADJECTIVES.length)];
        String noun = NOUNS[RANDOM.nextInt(NOUNS.length)];
        return adjective + "的" + noun + digits;
    }

    private static String randomDigits(int count) {
        StringBuilder sb = new StringBuilder(count);
        for (int i = 0; i < count; i++) {
            sb.append(RANDOM.nextInt(10));
        }
        return sb.toString();
    }
}
