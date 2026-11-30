package com.skillhelper.rag.vo;

import lombok.Data;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName AiModelTestVo.java
 */

/**
 * 模型连通性自检结果。
 *
 * 为什么要做这个接口：配置 AI 模块时最常见的三个失败——
 * 密钥写错、base-url 与密钥不是同一家、模型名不存在——
 * 在页面上的表现**完全一样**：都是「智能助手暂时不可用」。
 * 这个接口会把上游返回的原始错误（例如 "Token is invalid."、"model not found"）
 * 原样带出来，配置时不必再去翻服务日志。
 */
@Data
public class AiModelTestVo {

    /** 对话模型是否连通 */
    private Boolean chatOk;

    private String chatModel;

    private String chatBaseUrl;

    /** 连通时的回复摘要，或失败时的原始错误 */
    private String chatMessage;

    private Long chatCostMs;

    /** 向量模型是否连通 */
    private Boolean embeddingOk;

    private String embeddingModel;

    private String embeddingBaseUrl;

    /** 配置声明的维度 */
    private Integer expectedDimension;

    /** 服务端实际返回的维度；连通时才有值 */
    private Integer actualDimension;

    private String embeddingMessage;

    private Long embeddingCostMs;

    /**
     * 对话模型实际在用的密钥指纹：前 6 位 + **** + 后 4 位 + 字符数。
     *
     * 为什么要暴露这个：配置 AI 模块时最常见的问题不是「密钥错」，
     * 而是「你以为配的是 A，其实程序读的是 B」——比如改错了文件、
     * 改完没重启、或者从控制台复制到的是脱敏值 sk-****abcd。
     * 看到指纹就能立刻和粘贴板/控制台里的值对上，不用再猜。
     *
     * 只露出 6+4 位，中间打码，够核对又不至于泄露完整密钥。
     */
    private String chatKeyFingerprint;

    private String embeddingKeyFingerprint;

    /** 一句话总结，可直接展示 */
    private String summary;
}
