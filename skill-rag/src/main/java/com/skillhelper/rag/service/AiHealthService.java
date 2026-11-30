package com.skillhelper.rag.service;

import com.skillhelper.rag.config.RagAiProperties;
import com.skillhelper.rag.llm.LlmException;
import com.skillhelper.rag.vo.AiModelTestVo;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.model.output.Response;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName AiHealthService.java
 */

/**
 * 模型连通性自检：真的发一次请求，把上游的原始错误带回来。
 *
 * 为什么值得专门做一个服务：
 *   「密钥错了」「base-url 和密钥不是同一家」「模型名写错」「账户欠费」
 *   在页面上的表现一模一样，都是「智能助手暂时不可用」。
 *   没有这个自检，每次都要去翻服务端日志才能知道到底是哪一条。
 *   有了它，配置阶段点一下 /internal/rag/test 就能看到
 *   "模型服务鉴权失败：API Key 无效或未配置：Token is invalid." 这种一眼能定位的结论。
 *
 * 两个模型分别独立 try/catch：
 *   一个是坏的不该把另一个的结论也吞掉（密钥通常是两把，只错一把很常见）。
 *
 * 成本：一次对话约十几个 token，一次向量化一条短文本，
 * 调用一次远小于一分钱，可以放心点。
 */
@Slf4j
@Service
public class AiHealthService {

    /** 自检用的探针文本，越短越省钱，但要有真实语义才能过某些服务的校验 */
    private static final String EMBEDDING_PROBE = "连通性测试";

    private final ChatModel chatModel;
    private final EmbeddingModel embeddingModel;
    private final RagAiProperties properties;

    public AiHealthService(ChatModel chatModel, EmbeddingModel embeddingModel, RagAiProperties properties) {
        this.chatModel = chatModel;
        this.embeddingModel = embeddingModel;
        this.properties = properties;
    }

    public AiModelTestVo test() {
        AiModelTestVo vo = new AiModelTestVo();
        vo.setChatModel(properties.getChat().getModel());
        vo.setChatBaseUrl(properties.getChat().getBaseUrl());
        vo.setEmbeddingModel(properties.getEmbedding().getModel());
        vo.setEmbeddingBaseUrl(properties.getEmbedding().getBaseUrl());
        vo.setExpectedDimension(properties.getEmbedding().getDimension());
        // 把「程序实际读到的」密钥指纹带出去，方便和粘贴板/控制台直接对照
        vo.setChatKeyFingerprint(fingerprint(properties.getChat().getApiKey()));
        vo.setEmbeddingKeyFingerprint(fingerprint(properties.getEmbedding().getApiKey()));

        testChat(vo);
        testEmbedding(vo);

        List<String> problems = new ArrayList<>();
        if (!Boolean.TRUE.equals(vo.getChatOk())) {
            problems.add("对话模型不可用");
        }
        if (!Boolean.TRUE.equals(vo.getEmbeddingOk())) {
            problems.add("向量模型不可用");
        }
        if (problems.isEmpty()) {
            // 维度不一致是个「不报错但结果全错」的问题，必须单独提醒
            if (vo.getActualDimension() != null && vo.getExpectedDimension() != null
                    && !vo.getActualDimension().equals(vo.getExpectedDimension())) {
                vo.setSummary("两个模型都连通，但向量维度不一致：配置 " + vo.getExpectedDimension()
                        + "，实际返回 " + vo.getActualDimension()
                        + "。请把 skillhelper.ai.embedding.dimension 改成实际值后重建知识库。");
            } else {
                vo.setSummary("两个模型都连通，可以正常问答。");
            }
        } else {
            vo.setSummary(String.join("；", problems) + "，详情见对应 message 字段。");
        }
        return vo;
    }

    private void testChat(AiModelTestVo vo) {
        if (!properties.chatReady()) {
            vo.setChatOk(false);
            vo.setChatMessage("未配置：请检查 skillhelper.ai.chat.api-key / base-url / model");
            return;
        }
        long start = System.currentTimeMillis();
        try {
            String reply = chatModel.chat("这是一次连通性测试，请只回复两个字：正常");
            vo.setChatOk(true);
            vo.setChatMessage("连通，回复：" + truncate(reply));
        } catch (Throwable e) {
            vo.setChatOk(false);
            vo.setChatMessage(describe(e));
            log.warn("对话模型自检失败: {}", e.getMessage());
        } finally {
            vo.setChatCostMs(System.currentTimeMillis() - start);
        }
    }

    private void testEmbedding(AiModelTestVo vo) {
        if (!properties.embeddingReady()) {
            vo.setEmbeddingOk(false);
            vo.setEmbeddingMessage("未配置：请检查 skillhelper.ai.embedding.api-key / base-url / model");
            return;
        }
        long start = System.currentTimeMillis();
        try {
            Response<Embedding> response = embeddingModel.embed(EMBEDDING_PROBE);
            Embedding embedding = response == null ? null : response.content();
            if (embedding == null) {
                vo.setEmbeddingOk(false);
                vo.setEmbeddingMessage("连通但没有返回向量，请检查模型名是否正确");
            } else {
                vo.setEmbeddingOk(true);
                vo.setActualDimension(embedding.dimension());
                vo.setEmbeddingMessage("连通，返回 " + embedding.dimension() + " 维向量");
            }
        } catch (Throwable e) {
            vo.setEmbeddingOk(false);
            vo.setEmbeddingMessage(describe(e));
            log.warn("向量模型自检失败: {}", e.getMessage());
        } finally {
            vo.setEmbeddingCostMs(System.currentTimeMillis() - start);
        }
    }

    /**
     * 把异常翻译成「能照着改配置」的一句话。
     *
     * LlmException 里已经带了 HTTP 状态码和上游原始响应，这里再补一层
     * 「该去改哪个配置项」的提示 —— 光说 401 不等于告诉人怎么办。
     */
    private String describe(Throwable e) {
        String message = e == null ? "" : String.valueOf(e.getMessage());
        String base = message.isBlank() ? e.getClass().getSimpleName() : message;
        if (e instanceof LlmException llmException && llmException.getRawBody() != null
                && !base.contains(llmException.getRawBody())) {
            base = base + "（上游原文：" + llmException.getRawBody() + "）";
        }
        if (message.contains("鉴权失败") || message.contains("401")) {
            return base + " → 请核对该模型的 api-key，以及 base-url 与密钥是不是同一家的服务";
        }
        if (message.contains("模型服务地址或模型名不存在") || message.contains("404")) {
            return base + " → 请核对 model 名称；不同厂商的模型名不能混用";
        }
        if (message.contains("余额")) {
            return base + " → 账户余额不足，充值后再试";
        }
        if (message.contains("无法连接")) {
            return base + " → 网络不通，请检查是否需要用代理或换成本地模型（Ollama）";
        }
        return base;
    }

    private static String truncate(String text) {
        if (text == null) {
            return "";
        }
        String oneLine = text.replaceAll("\\s+", " ").trim();
        return oneLine.length() <= 60 ? oneLine : oneLine.substring(0, 60) + "...";
    }

    /**
     * 密钥指纹：前 6 位 + **** + 后 4 位 +（字符数）。
     *
     * 为什么要做这个：密钥类问题里真正难缠的不是「填错了」，
     * 而是「填的和程序读到的不是同一个值」——改错文件、改完没重启、
     * 或者从控制台复制到了脱敏值（新版百炼 Key 关闭创建弹窗后，
     * 列表里只剩 sk-****abcd 这种掩码，复制出来当然不能用）。
     * 打印指纹之后，跟粘贴板对一眼就知道是不是同一个值。
     */
    private static String fingerprint(String key) {
        if (key == null || key.isBlank()) {
            return "空（未配置）";
        }
        String value = key.trim();
        String head = value.length() >= 6 ? value.substring(0, 6) : value;
        String tail = value.length() >= 4 ? value.substring(value.length() - 4) : value;
        String masked = value.contains("*") ? "，注意：内容里含 * 号，像是复制到了脱敏值" : "";
        return head + "****" + tail + "（" + value.length() + " 字符" + masked + "）";
    }
}
