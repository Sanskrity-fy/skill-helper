package com.skillhelper.user.vo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TMessageVo.java
 */
/**
 * 站内消息出参。
 *
 * typeDesc 由 Service 用消息类型翻译后填入，避免前端在每个页面
 * 各维护一份「msgType → 中文」的映射表（那种表永远会漏更新）。
 */
@Data
public class TMessageVo {

    /*消息id*/
    private Long id;

    /*消息类型码：ORDER_STATUS / SKILL_AUDIT / CONSULT / COMMENT ...*/
    private String msgType;

    /*消息类型中文描述*/
    private String typeDesc;

    /*标题*/
    private String title;

    /*正文*/
    private String content;

    /*业务类型：ORDER / SKILL / CONSULT / COMMENT / NOTICE*/
    private String bizType;

    /*业务主键（跳转用）*/
    private String bizId;

    /*0未读 1已读*/
    private Integer isRead;

    /*已读时间*/
    private LocalDateTime readTime;

    /*创建时间*/
    private LocalDateTime createTime;
}
