package com.skillhelper.rag.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName RolePromptUpdateDto.java
 */

/**
 * 角色提示词更新请求体。
 *
 * 为什么快速提问用 List&lt;String&gt; 而不是数据库里那种 | 分隔字符串：
 *   前端编辑体验差（要教用户用 | 分隔），而且容易输错。
 *   接口层做一次转换，数据库仍然存单列字符串（三个角色的数据量不值得单开一张表）。
 */
@Data
public class RolePromptUpdateDto {

    @NotBlank(message = "角色码不能为空")
    private String roleCode;

    @NotBlank(message = "系统提示词不能为空")
    private String systemPrompt;

    private String welcomeMsg;

    private List<String> quickQuestions;

    /** 留空表示使用全局默认 */
    private BigDecimal temperature;

    /** 留空表示使用全局默认 */
    private Integer maxTokens;

    /** 留空表示使用全局默认 */
    private Integer retrieveTopK;

    /** 留空表示使用全局默认 */
    private BigDecimal minScore;

    private Integer status;
}
