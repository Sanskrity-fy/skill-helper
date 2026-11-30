package com.skillhelper.rag.service.model;

import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName ViolationCheck.java
 */

/**
 * 违规词检测结果。
 *
 * @param blocked        是否拦截整条提问（命中 action=1 的词才算拦截）
 * @param hitWords       命中的全部违规词（含仅记录档）
 * @param blockedWords   其中属于「拦截」档的词
 * @param blockedCategory 拦截词所属分类，用于生成提示语
 * @param reply          拦截时直接回给用户的文本；未拦截时为 null
 */
public record ViolationCheck(boolean blocked,
                             List<String> hitWords,
                             List<String> blockedWords,
                             String blockedCategory,
                             String reply) {

    public boolean hasHits() {
        return hitWords != null && !hitWords.isEmpty();
    }

    /** 未命中任何词 */
    public static ViolationCheck pass() {
        return new ViolationCheck(false, List.of(), List.of(), null, null);
    }

    /** 命中词以逗号拼接，写入 t_ai_chat_msg.hit_words */
    public String hitWordText() {
        return hitWords == null ? "" : String.join(",", hitWords);
    }
}
