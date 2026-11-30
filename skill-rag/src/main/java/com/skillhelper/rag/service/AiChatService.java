package com.skillhelper.rag.service;

import com.skillhelper.rag.dto.ChatAskDto;
import com.skillhelper.rag.vo.AiStatusVo;
import com.skillhelper.rag.vo.ChatGreetingVo;
import com.skillhelper.rag.vo.ChatMessageVo;
import com.skillhelper.rag.vo.ChatSessionVo;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName AiChatService.java
 */

/** AI 问答的编排层：角色 → 违规词 → 检索 → 拼提示词 → 流式问答 → 落库。 */
public interface AiChatService {

    /** 打开对话面板需要的信息（欢迎语、推荐问题、模型是否就绪） */
    ChatGreetingVo greeting(Long userId, String roleCode);

    /** 发起一次提问，返回 SSE 流 */
    SseEmitter stream(Long userId, ChatAskDto dto);

    /** 我的会话列表 */
    List<ChatSessionVo> sessions(Long userId);

    /** 某会话的历史消息 */
    List<ChatMessageVo> messages(Long userId, String sessionId);

    /** 删除（逻辑）会话 */
    void deleteSession(Long userId, String sessionId);

    /** AI 模块运行状态，管理端体检卡片用 */
    AiStatusVo status();
}
