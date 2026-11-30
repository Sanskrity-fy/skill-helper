package com.skillhelper.rag.vo;

import lombok.Data;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName IngestResultVo.java
 */

/**
 * 一份文档的向量化结果。
 *
 * 为什么要区分 reusedChunks 和 embeddedChunks：
 *   重建知识库时最容易被误解的现象是「点了重建但很快就结束了」。
 *   如果结果里写清「38 段中 35 段未变化直接复用、3 段重新向量化」，
 *   管理员就知道这是增量生效，而不是「没跑」。
 */
@Data
public class IngestResultVo {

    private String docCode;

    private String docName;

    /** 切分出的片段总数 */
    private Integer totalChunks;

    /** 本次真正调用向量模型的数量 */
    private Integer embeddedChunks;

    /** 命中内容哈希缓存、直接复用已有向量的数量 */
    private Integer reusedChunks;

    /** 0 待向量化 / 1 已完成 / 2 失败 */
    private Integer status;

    /** 结果说明，失败时是失败原因 */
    private String message;
}
