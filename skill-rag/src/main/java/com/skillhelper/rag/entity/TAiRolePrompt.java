package com.skillhelper.rag.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TAiRolePrompt.java
 */

/**
 * 角色系统提示词（t_ai_role_prompt）——需求里的「系统提示词分 3 个角色」。
 *
 * 三行数据，role_code 分别是 customer / provider / admin，
 * 与 t_role.role_code 是同一套编码，这样「用户角色」到「提示词」不需要维护第二张映射表。
 *
 * 各角色可以覆盖 temperature / maxTokens / topK / minScore：
 *   - 客户咨询要稳，温度低、topK 适中；
 *   - 管理员要看到更多依据，topK 和 minScore 会放宽。
 * 留空则回落到 yml 里的全局默认，所以「只想改提示词、不想管参数」的人不用填这些列。
 */
@Data
@TableName("t_ai_role_prompt")
public class TAiRolePrompt {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 角色码：customer / provider / admin */
    private String roleCode;

    /** 角色展示名 */
    private String roleName;

    /** 系统提示词正文；为空时启动由 prompts/{role}.txt 灌入 */
    private String systemPrompt;

    /** 提示词种子文件位置，仅作追溯 */
    private String promptSource;

    /** 打开对话面板时的欢迎语 */
    private String welcomeMsg;

    /** 推荐问题，多个用 | 分隔 */
    private String quickQuestions;

    /** 采样温度，留空用全局默认 */
    private BigDecimal temperature;

    /** 单次回答长度上限，留空用全局默认 */
    private Integer maxTokens;

    /** 检索片段条数，留空用全局默认 */
    private Integer retrieveTopK;

    /** 相似度阈值，留空用全局默认 */
    private BigDecimal minScore;

    /** 1 启用 / 0 停用 */
    private Integer status;

    /** 逻辑删除：0 未删除 / 1 已删除 */
    private Integer isDeleted;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
