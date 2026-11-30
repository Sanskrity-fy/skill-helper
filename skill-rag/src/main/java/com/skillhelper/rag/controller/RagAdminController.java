package com.skillhelper.rag.controller;

import com.skillhelper.common.auth.RequiresPermission;
import com.skillhelper.common.result.Result;
import com.skillhelper.rag.dto.RolePromptUpdateDto;
import com.skillhelper.rag.dto.SensitiveWordSaveDto;
import com.skillhelper.rag.entity.TAiSensitiveWord;
import com.skillhelper.rag.service.AiChatService;
import com.skillhelper.rag.service.AiHealthService;
import com.skillhelper.rag.service.RagIngestService;
import com.skillhelper.rag.service.RolePromptService;
import com.skillhelper.rag.service.SensitiveWordService;
import com.skillhelper.rag.vo.AiModelTestVo;
import com.skillhelper.rag.vo.AiStatusVo;
import com.skillhelper.rag.vo.IngestResultVo;
import com.skillhelper.rag.vo.RagChunkVo;
import com.skillhelper.rag.vo.RagDocVo;
import com.skillhelper.rag.vo.RolePromptVo;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName RagAdminController.java
 */

/**
 * AI 知识库管理端接口。
 *
 * 整个类挂 {@code @RequiresPermission("ai:manage")}，只有管理员能调。
 * 为什么必须锁死：
 *   - 重建知识库会真的调用付费的向量接口，谁都能点等于谁都能烧钱；
 *   - 改系统提示词会改变全平台用户的问答风格与口径；
 *   - 增删违规词等于改风控策略，删掉一条拦截词就可能放过一类违规提问。
 * 这三件事没有一件适合开放给普通用户。
 *
 * 权限码 ai:manage 由 sql/rag_v1.sql 第 9 部分写入并授予 admin。
 * 注意：权限码是登录时随登录响应下发的，加完权限码必须重新登录才生效。
 */
@Slf4j
@RestController
@RequestMapping("/rag/admin")
@RequiresPermission("ai:manage")
public class RagAdminController {

    @Resource
    private RagIngestService ingestService;

    @Resource
    private RolePromptService rolePromptService;

    @Resource
    private SensitiveWordService sensitiveWordService;

    @Resource
    private AiChatService chatService;

    @Resource
    private AiHealthService healthService;

    // ------------------------------------------------------------------
    // 运行状态
    // ------------------------------------------------------------------

    /** 体检卡片：模型是否就绪、知识库有多少切片、切分参数是多少 */
    @GetMapping("/status")
    public Result<AiStatusVo> status() {
        return Result.success(chatService.status());
    }

    /**
     * 测试两个模型是否真的连通（会实际发一次最小请求，成本不到一分钱）。
     *
     * 与 /status 的区别：/status 只看「配置项填没填」，
     * 这个接口看「填的到底对不对」——密钥错、模型名错、余额不足都会在这里暴露。
     */
    @GetMapping("/test")
    public Result<AiModelTestVo> testModels() {
        return Result.success(healthService.test());
    }

    // ------------------------------------------------------------------
    // 知识文档
    // ------------------------------------------------------------------

    /** 文档列表 */
    @GetMapping("/docs")
    public Result<List<RagDocVo>> docs() {
        return Result.success(ingestService.listDocs());
    }

    /** 某文档的切片清单（看切分效果、确认重叠是否生效） */
    @GetMapping("/docs/{docId}/chunks")
    public Result<List<RagChunkVo>> chunks(@PathVariable("docId") Long docId) {
        return Result.success(ingestService.listChunks(docId));
    }

    /**
     * 重建全部知识库。
     *
     * @param force true = 忽略内容哈希，全量重新向量化。
     *              默认 false：只重算改动过的片段，省钱也快得多。
     */
    @PostMapping("/ingest")
    public Result<List<IngestResultVo>> ingest(
            @RequestParam(value = "force", defaultValue = "false") boolean force) {
        log.info("管理端触发知识库重建: force={}", force);
        return Result.success(ingestService.ingestAll(force));
    }

    /** 重建单份文档 */
    @PostMapping("/ingest/{docCode}")
    public Result<IngestResultVo> ingestOne(@PathVariable("docCode") String docCode,
                                            @RequestParam(value = "force", defaultValue = "false") boolean force) {
        return Result.success(ingestService.ingestOne(docCode, force));
    }

    // ------------------------------------------------------------------
    // 角色提示词
    // ------------------------------------------------------------------

    @GetMapping("/prompts")
    public Result<List<RolePromptVo>> prompts() {
        return Result.success(rolePromptService.list());
    }

    /** 更新某角色的系统提示词（改完下一轮提问立即生效，不需要重启） */
    @PutMapping("/prompts")
    public Result<RolePromptVo> updatePrompt(@RequestBody @Valid RolePromptUpdateDto dto) {
        return Result.success(rolePromptService.update(dto));
    }

    // ------------------------------------------------------------------
    // 违规词
    // ------------------------------------------------------------------

    @GetMapping("/words")
    public Result<List<TAiSensitiveWord>> words() {
        return Result.success(sensitiveWordService.list());
    }

    /** 新增或修改违规词（dto.id 为空即新增） */
    @PostMapping("/words")
    public Result<TAiSensitiveWord> saveWord(@RequestBody @Valid SensitiveWordSaveDto dto) {
        return Result.success(sensitiveWordService.save(dto));
    }

    /** 删除违规词（逻辑删除，保留记录便于追溯谁在什么时候删过什么词） */
    @DeleteMapping("/words/{id}")
    public Result<Void> deleteWord(@PathVariable("id") Long id) {
        sensitiveWordService.remove(id);
        return Result.success(null);
    }
}
