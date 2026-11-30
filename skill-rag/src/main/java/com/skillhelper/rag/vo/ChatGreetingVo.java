package com.skillhelper.rag.vo;

import lombok.Data;

import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName ChatGreetingVo.java
 */

/**
 * 打开对话面板时需要的全部信息（一次请求拿齐，避免面板打开时才三次串行请求）。
 *
 * 把 chatReady / embeddingReady 一起返回是刻意的：
 *   密钥没配时，前端应该直接显示「智能助手尚未配置模型密钥」，
 *   而不是让用户输入一大段问题、等 30 秒、再看到一句「未配置」。
 */
@Data
public class ChatGreetingVo {

    /** 实际生效的角色码（可能被服务端纠正过，前端以这个为准） */
    private String roleCode;

    /** 角色展示名，面板标题用 */
    private String roleName;

    /** 欢迎语，按角色不一样 */
    private String welcomeMsg;

    /** 推荐问题按钮 */
    private List<String> quickQuestions;

    /** 对话模型是否就绪 */
    private Boolean chatReady;

    /** 向量模型是否就绪 */
    private Boolean embeddingReady;

    /** 未就绪时的说明，前端的灰色提示条直接展示这句话 */
    private String notReadyReason;
}
