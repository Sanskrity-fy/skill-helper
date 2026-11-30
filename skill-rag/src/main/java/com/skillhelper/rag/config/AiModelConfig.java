package com.skillhelper.rag.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.skillhelper.rag.llm.LlmHttpClient;
import com.skillhelper.rag.llm.OpenAiCompatibleChatModel;
import com.skillhelper.rag.llm.OpenAiCompatibleEmbeddingModel;
import com.skillhelper.rag.llm.OpenAiCompatibleStreamingChatModel;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.embedding.EmbeddingModel;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName AiModelConfig.java
 */

/**
 * 三个模型 Bean 的装配。
 *
 * 为什么这些类不自己加 @Component，而在这里手工 new：
 *   它们都是 langchain4j 接口的实现（EmbeddingModel / ChatModel / StreamingChatModel），
 *   一旦加上 @Component，Spring 会按「类型」把它们当成可注入的候选。
 *   将来如果有人再接一个真正的 langchain4j 官方适配器（比如 langchain4j-open-ai），
 *   同一个接口就会出现两个 Bean，注入点直接报
 *   "expected single matching bean but found 2"，而且报错位置在很远的地方。
 *   在配置类里显式装配，等于把「本项目只有一个向量模型、一个对话模型」这件事写死在一个地方，
 *   换实现只改这个文件，报错也集中在这里。
 *
 * 三个 Bean 都用接口类型声明返回，是为了让上层（RagIngestService / AiChatService）
 * 只依赖 langchain4j 的抽象。这一点很关键：
 *   上层代码里出现的是 {@code embeddingModel.embedAll(segments)}，
 *   完全不知道自己面对的是国产向量服务、OpenAI 还是本地 Ollama。
 *   这正是需求里「框架用 langchain4j」应该落到的地方——不是引个 jar 就叫用了框架。
 */
@Configuration
public class AiModelConfig {

    /**
     * 向量模型：把文本变成 float[]。
     *
     * 注意：这里【不】校验 apiKey 是否为空。
     * 密钥没配时 Bean 照样创建，只是真正调用时会抛出带明确原因的 LlmException，
     * 管理端 /rag/admin/status 也能显示「向量模型未配置」。
     * 如果在这里 fail-fast，密钥一缺整个服务就起不来，
     * 管理员连打开管理端去补配置的机会都没有。
     */
    @Bean
    public EmbeddingModel embeddingModel(LlmHttpClient httpClient, RagAiProperties properties) {
        return new OpenAiCompatibleEmbeddingModel(httpClient, properties.getEmbedding());
    }

    /** 非流式对话模型：给「不需要逐字输出」的场景用（如后台试运行、将来接 AiServices） */
    @Bean
    public ChatModel chatModel(LlmHttpClient httpClient, RagAiProperties properties) {
        return new OpenAiCompatibleChatModel(httpClient, properties.getChat());
    }

    /**
     * 流式对话模型：前端右下角机器人用的就是它。
     *
     * 需要 ObjectMapper 是因为流式响应是一行行 JSON 帧，得逐帧解析出 delta.content。
     * 用 Spring 容器里的那个 ObjectMapper（而不是 new 一个）是为了和全局的
     * Jackson 配置保持一致，避免出现序列化行为不一致的诡异问题。
     */
    @Bean
    public StreamingChatModel streamingChatModel(LlmHttpClient httpClient,
                                                 ObjectMapper objectMapper,
                                                 RagAiProperties properties) {
        return new OpenAiCompatibleStreamingChatModel(httpClient, objectMapper, properties.getChat());
    }
}
