package com.skillhelper.rag.service;

import com.skillhelper.rag.dto.SensitiveWordSaveDto;
import com.skillhelper.rag.entity.TAiSensitiveWord;
import com.skillhelper.rag.service.model.ViolationCheck;

import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName SensitiveWordService.java
 */

/** 违规词检测与维护。 */
public interface SensitiveWordService {

    /** 检测一段用户输入，返回命中情况与是否拦截 */
    ViolationCheck check(String text);

    /** 管理端列表（含停用的，管理员需要看到全貌） */
    List<TAiSensitiveWord> list();

    /** 新增或修改（dto.id 为空即新增） */
    TAiSensitiveWord save(SensitiveWordSaveDto dto);

    /** 逻辑删除 */
    void remove(Long id);

    /** 启用中的词条数，状态接口用 */
    int enabledCount();
}
