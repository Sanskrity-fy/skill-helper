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
@Data
@TableName("t_ai_chat_session")
public class TAiChatSession {
    /*主键id*/
    @TableId(type = IdType.AUTO)
    private Long id;

    /*会话唯一id*/
    private String sessionId;

    /*所属用户id*/
    private Long userId;

    /*会话标题*/
    private String sessionTitle;

    /*会话过期时间*/
    private LocalDateTime expireTime;

    /*逻辑删除(0 未删除 1 已删除)*/
    private Integer isDeleted;

    /*创建时间*/
    private LocalDateTime createTime;

    /*更新时间*/
    private LocalDateTime updateTime;
}