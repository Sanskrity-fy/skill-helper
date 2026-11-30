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
 * @fileName TAiChatSession.java
 */

/**
 * AI 问答会话（t_ai_chat_session）。
 *
 * userRole 是「会话创建时的角色快照」，不是每次都实时查库：
 * 用户角色会变（管理员可能被降级），历史对话应当保持当时的视角回放，
 * 否则回看旧对话会出现「以买家身份问的问题，却被管理员提示词解释过」的错乱。
 */
@Data
@TableName("t_ai_chat_session")
public class TAiChatSession {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 会话唯一标识（32 位无横线 UUID） */
    private String sessionId;

    /** 所属用户 id，来自网关注入的 X-User-Id */
    private Long userId;

    /** 会话创建时的角色快照 */
    private String userRole;

    /** 会话标题，取首条提问前 30 字 */
    private String sessionTitle;

    /** 消息条数（提问 + 回答各算一条） */
    private Integer msgCount;

    /** 最后一次对话时间，会话列表按它倒序 */
    private LocalDateTime lastActiveTime;

    /** 过期时间，留给后续定时清理 */
    private LocalDateTime expireTime;

    /** 逻辑删除：0 未删除 / 1 已删除 */
    private Integer isDeleted;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
