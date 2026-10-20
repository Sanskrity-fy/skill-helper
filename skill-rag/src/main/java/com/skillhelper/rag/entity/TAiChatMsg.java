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
@Data
@TableName("t_ai_chat_msg")
public class TAiChatMsg {
    /*主键id*/
    @TableId(type = IdType.AUTO)
    private Long id;

    /*会话id*/
    private String sessionId;

    /*消息类型(1用户提问 2AI回答)*/
    private Integer msgRole;

    /*消息内容*/
    private String msgContent;

    /*逻辑删除(0 未删除 1 已删除)*/
    private Integer isDeleted;

    /*创建时间*/
    private LocalDateTime createTime;
}