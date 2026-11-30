package com.skillhelper.rag.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName RolePromptVo.java
 */

/** 管理端角色提示词项。 */
@Data
public class RolePromptVo {

    private Long id;

    private String roleCode;

    private String roleName;

    /** 系统提示词全文（管理端编辑框直接绑定它） */
    private String systemPrompt;

    private String welcomeMsg;

    /** 数据库里是 | 分隔的字符串，出参时拆成数组方便前端渲染 */
    private List<String> quickQuestions;

    private BigDecimal temperature;

    private Integer maxTokens;

    private Integer retrieveTopK;

    private BigDecimal minScore;

    private Integer status;

    private LocalDateTime updateTime;
}
