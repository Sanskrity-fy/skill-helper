package com.skillhelper.rag.vo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName ChatSessionVo.java
 */

/** 会话列表项。 */
@Data
public class ChatSessionVo {

    private String sessionId;

    private String sessionTitle;

    private String userRole;

    private Integer msgCount;

    private LocalDateTime lastActiveTime;

    private LocalDateTime createTime;
}
