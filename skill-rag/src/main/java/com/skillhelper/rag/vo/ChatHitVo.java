package com.skillhelper.rag.vo;

import lombok.Data;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName ChatHitVo.java
 */

/**
 * 一条「参考来源」——RAG 检索命中的知识片段。
 *
 * 为什么要回给前端而不是只在后台记日志：
 *   这是 RAG 与「纯大模型问答」最本质的区别，也是答辩时唯一的硬证据：
 *   能指着回答下面那行「依据：支付与退款规则说明 第 3 段（相似度 0.82）」说明
 *   这句话不是模型编的，而是从知识库里检索出来的。
 *   同时它对用户也有实际价值——用户可以自己去核对原文。
 */
@Data
public class ChatHitVo {

    /** 文档展示名 */
    private String docName;

    /** 文档编码 */
    private String docCode;

    /** 该片段在文档内的序号（从 0 开始） */
    private Integer chunkIndex;

    /** 余弦相似度，0~1，越高越相关 */
    private Double score;

    /** 片段正文摘要（截取前 80 字），前端折叠展示 */
    private String snippet;
}
