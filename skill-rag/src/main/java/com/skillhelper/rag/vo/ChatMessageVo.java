package com.skillhelper.rag.vo;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName ChatMessageVo.java
 */

/** 历史消息项。 */
@Data
public class ChatMessageVo {

    private Long id;

    /** 1 用户提问 / 2 AI 回答 */
    private Integer msgRole;

    /** 消息正文（AI 侧为 Markdown） */
    private String content;

    /** 该轮回答的依据片段；用户消息恒为空 */
    private List<ChatHitVo> sources;

    /** 该轮命中的违规词；正常消息为空 */
    private String hitWords;

    private LocalDateTime createTime;
}
