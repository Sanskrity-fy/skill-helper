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
 * @project skill-helper
 * @fileName TAiSensitiveWord.java
 */

/**
 * 违规词（t_ai_sensitive_word）。
 *
 * action 两档的取舍见 sql/rag_v1.sql 里这张表的注释，一句话概括：
 *   「违法违禁」直接拦截，省 token 也避免模型被诱导；
 *   「辱骂 / 导流」只记录不拦截，因为直接拒答的体验比不拦更差，而运营仍然需要看到这些记录。
 */
@Data
@TableName("t_ai_sensitive_word")
public class TAiSensitiveWord {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 违规词；英文统一小写存，匹配时也转小写 */
    private String wordText;

    /** 分类：违法违禁 / 色情低俗 / 辱骂攻击 / 广告导流 / 诈骗风险 / 其他 */
    private String category;

    /** 1 拦截 / 2 仅记录 */
    private Integer action;

    /** 拦截时回给用户的提示语，为空用统一兜底文案 */
    private String hitTip;

    /** 1 启用 / 0 停用 */
    private Integer status;

    /** 逻辑删除：0 未删除 / 1 已删除 */
    private Integer isDeleted;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
