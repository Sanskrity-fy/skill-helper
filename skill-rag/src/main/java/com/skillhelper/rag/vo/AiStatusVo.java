package com.skillhelper.rag.vo;

import lombok.Data;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName AiStatusVo.java
 */

/**
 * AI 模块运行状态（管理端首页的「体检卡片」）。
 *
 * 这个接口的存在理由：RAG 出问题时症状全是「回答不准」「检索不到」，
 * 而根因可能是密钥没配、向量没建、模型名写错、维度不匹配——现象一样原因完全不同。
 * 把这些关键量一次性摊开，排查从「猜」变成「看」。
 */
@Data
public class AiStatusVo {

    /** 对话模型是否就绪（密钥 / 地址 / 模型名是否齐全） */
    private Boolean chatReady;

    private String chatModel;

    private String chatBaseUrl;

    /** 向量模型是否就绪 */
    private Boolean embeddingReady;

    private String embeddingModel;

    private String embeddingBaseUrl;

    /** 配置声明的维度 */
    private Integer embeddingDimension;

    /** 知识文档总数 */
    private Integer docCount;

    /** 已成功向量化的切片总数 */
    private Integer chunkCount;

    /** 当前已装载进内存的切片数（为 0 说明还没人问过，或装载失败） */
    private Integer cachedCount;

    /** 上次装载时间戳（毫秒），null 表示未装载 */
    private Long loadedAt;

    /** 启用的违规词条数 */
    private Integer sensitiveWordCount;

    /** 切分参数，展示出来便于核对「重叠 150 字符」这类需求是否真的生效 */
    private Integer segmentSize;

    private Integer overlap;

    /** 一句话结论：各项是否齐备，可直接展示 */
    private String summary;
}
