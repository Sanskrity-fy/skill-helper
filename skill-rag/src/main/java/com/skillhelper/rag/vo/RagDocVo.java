package com.skillhelper.rag.vo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName RagDocVo.java
 */

/** 管理端知识文档列表项。 */
@Data
public class RagDocVo {

    private Long id;

    private String docCode;

    private String docName;

    private String docSource;

    private String docDesc;

    private String docType;

    /** ALL 或 customer,provider,admin 的组合 */
    private String roleScope;

    private Integer version;

    private Integer charCount;

    private Integer chunkCount;

    /** 0 待向量化 / 1 已完成 / 2 失败 */
    private Integer parseStatus;

    private String parseStatusLabel;

    private String failReason;

    private LocalDateTime updateTime;
}
