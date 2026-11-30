package com.skillhelper.rag.service;

import com.skillhelper.rag.dto.RolePromptUpdateDto;
import com.skillhelper.rag.service.model.ResolvedPrompt;
import com.skillhelper.rag.vo.RolePromptVo;

import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName RolePromptService.java
 */

/** 角色系统提示词（三套提示词）的读取与维护。 */
public interface RolePromptService {

    /**
     * 取某角色最终生效的问答配置（提示词 + 该角色的模型参数，空值已用全局默认填补）。
     *
     * 库里查不到这个角色时返回一套「兜底提示词」而不是抛异常：
     * 提示词表被误删一行不该让整个问答功能不可用。
     */
    ResolvedPrompt resolve(String roleCode);

    /** 管理端列表 */
    List<RolePromptVo> list();

    /** 管理端更新（按 roleCode 更新已有行；不存在则插入） */
    RolePromptVo update(RolePromptUpdateDto dto);

    /**
     * 该角色的提示词正文是否还是空的（需要从种子文件灌入）。
     *
     * 为什么种子要由启动流程来做，而不是写死在 SQL 里：
     * 提示词正文是长文本，放在 .txt 里可以 diff、可以 review、改错了一段能单独回滚；
     * 塞进 INSERT 语句里则变成一大坨转义字符串，谁都不敢改。
     * 所以 SQL 只建行，正文由这里从 classpath 灌入。
     */
    boolean needsSeed(String roleCode);

    /** 把种子文件里的提示词正文写入该角色 */
    void seedSystemPrompt(String roleCode, String systemPrompt);
}
