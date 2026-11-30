package com.skillhelper.rag.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.skillhelper.rag.config.RagAiProperties;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.chat.response.ChatResponseMetadata;
import dev.langchain4j.model.output.FinishReason;
import dev.langchain4j.model.output.TokenUsage;
import lombok.extern.slf4j.Slf4j;

import java.util.Map;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName OpenAiCompatibleChatModel.java
 */

/**
 * 把 DeepSeek（或任何 OpenAI 兼容的对话服务）适配成 langchain4j 的 {@link ChatModel}（非流式）。
 *
 * 为什么非流式也要实现：
 *   1) 向量化重建、提示词「试运行」这类场景不需要逐字输出，一次拿完整结果更简单；
 *   2) langchain4j 的高层封装（AiServices / ContentRetriever 组合）走的是 ChatModel 接口，
 *      只有流式模型是喂不进去的。留一个非流式实现，将来接官方高级 API 不用返工。
 *
 * 实现要点：只重写 doChat。接口的 chat(...) 系列 default 方法会做「监听器包装 + 参数合并」
 * 然后调用 doChat，重写 doChat 等于同时拿到了这套框架能力，又不用管那堆重载。
 */
@Slf4j
public class OpenAiCompatibleChatModel implements ChatModel {

    private final LlmHttpClient http;
    private final RagAiProperties.Chat config;

    public OpenAiCompatibleChatModel(LlmHttpClient http, RagAiProperties.Chat config) {
        this.http = http;
        this.config = config;
    }

    @Override
    public ChatResponse doChat(ChatRequest chatRequest) {
        Map<String, Object> body = OpenAiChatProtocol.buildBody(
                chatRequest, config.getModel(), config.getTemperature(), config.getMaxTokens(), false);

        JsonNode root = http.postJson(endpoint(), config.getApiKey(), body, config.getTimeoutSeconds());
        String content = OpenAiChatProtocol.extractContent(root);

        ChatResponseMetadata.Builder<?> metadata = ChatResponseMetadata.builder();
        // 优先用上游回报的模型名：DeepSeek 会把 deepseek-chat 解析成带日期的具体版本，
        // 记下来才能对上账（同一个别名在不同时间可能指向不同快照）
        metadata.modelName(root.path("model").asText(config.getModel()));
        int[] usage = OpenAiChatProtocol.extractUsage(root);
        if (usage != null) {
            metadata.tokenUsage(new TokenUsage(usage[0], usage[1]));
        }
        metadata.finishReason(FinishReason.STOP);

        return ChatResponse.builder()
                .aiMessage(AiMessage.from(content))
                .metadata(metadata.build())
                .build();
    }

    private String endpoint() {
        return trimTrailingSlash(config.getBaseUrl()) + "/chat/completions";
    }

    private static String trimTrailingSlash(String base) {
        String value = base == null ? "" : base.trim();
        while (value.endsWith("/")) {
            value = value.substring(0, value.length() - 1);
        }
        return value;
    }
}
