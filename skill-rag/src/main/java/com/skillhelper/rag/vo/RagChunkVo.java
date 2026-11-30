package com.skillhelper.rag.vo;

import lombok.Data;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName RagChunkVo.java
 */

/**
 * 管理端切片详情项。
 *
 * 刻意不含 embedding 字节串：一段 500 字的切片向量是 4KB 二进制，
 * 列表页把几十上百条一起返回既没意义也让响应体膨胀。
 * 这里只给「维度 / 模长」这类能帮助判断向量是否正常的元信息。
 */
@Data
public class RagChunkVo {

    private Long id;

    private Integer chunkIndex;

    private String content;

    private Integer charCount;

    private Integer dim;

    private Double norm;

    private String embeddingModel;

    /** 0 待向量化 / 1 已完成 / 2 失败 */
    private Integer embeddingStatus;

    private String failReason;
}
