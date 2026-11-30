package com.skillhelper.rag.service.model;

import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName ResolvedPrompt.java
 */

/**
 * 「某个角色最终生效的一套问答配置」。
 *
 * 为什么要有这个中间对象，而不是各处直接读 t_ai_role_prompt：
 *   数据库里 temperature / max_tokens / top_k / min_score 四列允许为 NULL，
 *   意思是「用全局默认」。如果每个使用点各自写一遍「为 null 就取 yml 默认」，
 *   迟早有一处漏写，表现就是「提示词改了但参数没生效」这种很难看的问题。
 *   在解析阶段一次性把空值填补完，后面所有代码拿到的都是确定的值。
 *
 * @param roleCode       角色码
 * @param roleName       角色展示名
 * @param systemPrompt   系统提示词正文
 * @param welcomeMsg     欢迎语
 * @param quickQuestions 推荐问题
 * @param temperature    采样温度（已填补默认值）
 * @param maxTokens      回答长度上限（已填补默认值）
 * @param topK           检索片段条数（已填补默认值）
 * @param minScore       相似度阈值（已填补默认值）
 */
public record ResolvedPrompt(String roleCode,
                             String roleName,
                             String systemPrompt,
                             String welcomeMsg,
                             List<String> quickQuestions,
                             Double temperature,
                             Integer maxTokens,
                             int topK,
                             double minScore) {
}
