package com.skillhelper.rag.service;

import com.skillhelper.rag.service.model.RetrievedChunk;

import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName RagRetrieveService.java
 */

/** 知识库检索：把「一个问题」变成「几条最相关的知识片段」。 */
public interface RagRetrieveService {

    /**
     * @param question        用户问题原文
     * @param roleCode        当前角色，决定哪些文档可被检索到
     * @param topK            最多取几条
     * @param minScore        相似度阈值
     * @param maxContextChars 片段正文合计字数上限，超出按分数从低到高裁掉
     */
    List<RetrievedChunk> retrieve(String question, String roleCode,
                                  int topK, double minScore, int maxContextChars);

    /** 当前可检索的切片总数（内存缓存里的），状态接口用 */
    int candidateCount();
}
