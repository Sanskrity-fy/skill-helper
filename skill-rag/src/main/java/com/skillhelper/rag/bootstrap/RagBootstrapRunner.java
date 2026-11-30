package com.skillhelper.rag.bootstrap;

import com.skillhelper.rag.config.RagAiProperties;
import com.skillhelper.rag.service.RagIngestService;
import com.skillhelper.rag.service.RolePromptService;
import com.skillhelper.rag.vo.IngestResultVo;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName RagBootstrapRunner.java
 */

/**
 * 启动时做两件「一次性」的初始化工作：
 *
 * 1)【灌入三个角色的系统提示词】
 *    sql/rag_v1.sql 只建了三行空壳（role_code + 欢迎语 + 推荐问题），
 *    提示词正文放在 classpath:prompts/{role}.txt。
 *    这里发现 system_prompt 为空才灌，所以：
 *      - 首次启动自动完成初始化，不用手工执行额外脚本；
 *      - 管理员在后台改过的提示词不会被重启覆盖（因为已经不是空了）。
 *    为什么正文不放 SQL 里：长文本塞进 INSERT 会变成一大坨转义字符串，
 *    改一个标点都要重写整条语句，也没法 diff。
 *
 * 2)【知识库首次向量化】
 *    条件全部满足才做：开关打开 + 向量模型已配置 + 切片表为空。
 *    这样「答辩前忘了点重建」不会发生，而「只是重启服务」也不会重复花钱。
 *
 * 整个类必须「失败不影响启动」：
 *   这里做的都是锦上添花的初始化。如果因为网络不通、密钥写错导致抛异常，
 *   服务仍然要能起来——否则管理员连打开管理端去修配置的机会都没有。
 */
@Slf4j
@Component
public class RagBootstrapRunner implements ApplicationRunner {

    /** 三个角色的种子文件；与 t_role.role_code 一一对应 */
    private static final String[] ROLE_CODES = {"customer", "provider", "admin"};

    private final RolePromptService rolePromptService;
    private final RagIngestService ingestService;
    private final RagAiProperties properties;

    public RagBootstrapRunner(RolePromptService rolePromptService,
                              RagIngestService ingestService,
                              RagAiProperties properties) {
        this.rolePromptService = rolePromptService;
        this.ingestService = ingestService;
        this.properties = properties;
    }

    @Override
    public void run(ApplicationArguments args) {
        seedPrompts();
        autoIngest();
    }

    // ------------------------------------------------------------------
    // 1. 提示词种子
    // ------------------------------------------------------------------

    private void seedPrompts() {
        for (String roleCode : ROLE_CODES) {
            try {
                if (!rolePromptService.needsSeed(roleCode)) {
                    continue;
                }
                String text = readClasspathText("prompts/" + roleCode + ".txt");
                if (text == null || text.isBlank()) {
                    log.warn("角色提示词种子文件为空或不存在，跳过: prompts/{}.txt", roleCode);
                    continue;
                }
                rolePromptService.seedSystemPrompt(roleCode, text.trim());
            } catch (Exception e) {
                // 单个角色失败不阻塞启动，也不影响其它角色
                log.warn("初始化角色提示词失败: roleCode={}, err={}", roleCode, e.getMessage());
            }
        }
    }

    // ------------------------------------------------------------------
    // 2. 首次向量化
    // ------------------------------------------------------------------

    private void autoIngest() {
        RagAiProperties.Rag rag = properties.getRag();
        if (!Boolean.TRUE.equals(rag.getAutoIngest())) {
            log.info("自动向量化已关闭（skillhelper.ai.rag.auto-ingest=false），跳过");
            return;
        }
        if (!properties.embeddingReady()) {
            log.warn("向量模型未配置（skillhelper.ai.embedding.api-key 为空），跳过自动向量化。"
                    + "知识库检索将不可用，配置好后可在管理端点「重建知识库」");
            return;
        }
        try {
            int existing = ingestService.countChunks();
            if (existing > 0) {
                log.info("知识库已有 {} 条切片，跳过自动向量化（需要刷新内容请到管理端点「重建知识库」）", existing);
                return;
            }
            log.info("知识库为空，开始自动向量化…");
            List<IngestResultVo> results = ingestService.ingestAll(Boolean.TRUE.equals(rag.getIngestOnStartupForce()));
            long ok = results.stream().filter(r -> r.getStatus() != null && r.getStatus() == 1).count();
            int totalChunks = results.stream().mapToInt(r -> r.getTotalChunks() == null ? 0 : r.getTotalChunks()).sum();
            log.info("自动向量化完成：{}/{} 份文档成功，共 {} 条切片", ok, results.size(), totalChunks);
            results.stream()
                    .filter(r -> r.getStatus() == null || r.getStatus() != 1)
                    .forEach(r -> log.warn("文档向量化失败: docCode={}, err={}", r.getDocCode(), r.getMessage()));
        } catch (Exception e) {
            // 最典型的原因：密钥无效、余额不足、网络不通。
            // 服务照常启动，管理员在 /rag/admin/status 能看到具体原因
            log.warn("自动向量化失败（不影响服务启动，可在管理端重试）: {}", e.getMessage());
        }
    }

    private String readClasspathText(String path) throws IOException {
        ClassPathResource resource = new ClassPathResource(path);
        if (!resource.exists()) {
            return null;
        }
        try (InputStream in = resource.getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
