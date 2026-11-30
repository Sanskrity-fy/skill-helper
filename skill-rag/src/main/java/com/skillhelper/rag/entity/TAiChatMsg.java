package com.skillhelper.rag.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-09-30 15:19
 * @project skill-helper
 * @fileName TAiChatMsg.java
 */

/**
 * AI 问答消息（t_ai_chat_msg）。
 *
 * refDocs 存「这一轮回答依据了哪些知识片段」，格式 docCode#chunkIndex:score，
 * 多个用 | 分隔。前端把它渲染成回答下方的「参考来源」。
 * 这是 RAG 真正生效的可视化证据——能指着某句话说出它来自哪份文档第几段。
 */
@Data
@TableName("t_ai_chat_msg")
public class TAiChatMsg {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 所属会话 */
    private String sessionId;

    /** 所属用户 id */
    private Long userId;

    /** 1 用户提问 / 2 AI 回答 */
    private Integer msgRole;

    /** 消息正文（AI 侧为 Markdown） */
    private String msgContent;

    /** 命中的知识片段：docCode#chunkIndex:score，用 | 分隔 */
    private String refDocs;

    /** 命中的违规词，逗号分隔 */
    private String hitWords;

    /** 实际使用的大模型名 */
    private String modelName;

    /** 输入 token 数 */
    private Integer promptTokens;

    /** 输出 token 数 */
    private Integer completionTokens;

    /** 本轮耗时（毫秒） */
    private Integer costMs;

    /** 逻辑删除：0 未删除 / 1 已删除 */
    private Integer isDeleted;

    private LocalDateTime createTime;
}
