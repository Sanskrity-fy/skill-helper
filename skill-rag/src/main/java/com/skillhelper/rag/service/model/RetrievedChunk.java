package com.skillhelper.rag.service.model;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName RetrievedChunk.java
 */

/**
 * 一条检索命中结果（内部流转用，出参再转成 ChatHitVo 并截断正文）。
 *
 * @param docCode    文档编码
 * @param docName    文档名
 * @param chunkIndex 片段序号
 * @param score      余弦相似度
 * @param content    片段正文
 */
public record RetrievedChunk(String docCode,
                             String docName,
                             int chunkIndex,
                             double score,
                             String content) {
}
