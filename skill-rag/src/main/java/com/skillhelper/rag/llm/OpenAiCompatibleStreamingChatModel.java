package com.skillhelper.rag.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.skillhelper.rag.config.RagAiProperties;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.chat.response.ChatResponseMetadata;
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler;
import dev.langchain4j.model.output.FinishReason;
import dev.langchain4j.model.output.TokenUsage;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.util.Map;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName OpenAiCompatibleStreamingChatModel.java
 */

/**
 * 把 DeepSeek（或任何 OpenAI 兼容的对话服务）适配成 langchain4j 的
 * {@link StreamingChatModel}（流式输出）。
 *
 * 为什么问答一定要做流式：
 *   大模型生成 500 字大约要 10~20 秒。如果等全文生成完再返回，用户会盯着一个空白框
 *   十几秒，第一反应是「坏了」。流式输出让首字在 1 秒内出现，同样的等待时间体感完全不同。
 *
 * 实现要点：
 *   - 这个方法在异步线程里阻塞执行（由调用方用线程池递交），不能在 Servlet 请求线程里跑，
 *     否则会把 Tomcat 的工作线程占满；
 *   - 同时把增量拼成一个完整串，在 onCompleteResponse 里交回去——
 *     上层要用完整文本落库，不能靠上层自己再拼一遍（容易和这里的边界条件不一致）。
 */
@Slf4j
public class OpenAiCompatibleStreamingChatModel implements StreamingChatModel {

    private final LlmHttpClient http;
    private final ObjectMapper objectMapper;
    private final RagAiProperties.Chat config;

    public OpenAiCompatibleStreamingChatModel(LlmHttpClient http,
                                              ObjectMapper objectMapper,
                                              RagAiProperties.Chat config) {
        this.http = http;
        this.objectMapper = objectMapper;
        this.config = config;
    }

    @Override
    public void doChat(ChatRequest chatRequest, StreamingChatResponseHandler handler) {
        StringBuilder accumulated = new StringBuilder();
        // 用单元素数组承接 usage：SSE 回调是 lambda，改不了外部局部变量
        int[] usage = new int[]{0, 0};
        String[] resolvedModel = new String[]{config.getModel()};

        try {
            Map<String, Object> body = OpenAiChatProtocol.buildBody(
                    chatRequest, config.getModel(), config.getTemperature(), config.getMaxTokens(), true);

            http.streamSse(endpoint(), config.getApiKey(), body, data -> {
                JsonNode frame;
                try {
                    frame = objectMapper.readTree(data);
                } catch (IOException e) {
                    // 单帧解析失败不该中断整段回答：跳过这一帧继续读
                    log.warn("跳过无法解析的流式帧: {}", data.length() > 200 ? data.substring(0, 200) : data);
                    return;
                }

                // 上游偶尔会在帧里带 model，取到就覆盖默认值
                String frameModel = frame.path("model").asText("");
                if (!frameModel.isEmpty()) {
                    resolvedModel[0] = frameModel;
                }

                String delta = OpenAiChatProtocol.extractDelta(frame);
                if (delta != null) {
                    accumulated.append(delta);
                    handler.onPartialResponse(delta);
                }

                // DeepSeek 在 stream_options 未开启时通常不发 usage；
                // 发了就记下来，没发就保持 0（不瞎估）
                int[] frameUsage = OpenAiChatProtocol.extractUsage(frame);
                if (frameUsage != null) {
                    usage[0] = frameUsage[0];
                    usage[1] = frameUsage[1];
                }
            });

            ChatResponseMetadata.Builder<?> metadata = ChatResponseMetadata.builder();
            metadata.modelName(resolvedModel[0]);
            metadata.tokenUsage(new TokenUsage(usage[0], usage[1]));
            metadata.finishReason(FinishReason.STOP);

            handler.onCompleteResponse(ChatResponse.builder()
                    .aiMessage(AiMessage.from(accumulated.toString()))
                    .metadata(metadata.build())
                    .build());

        } catch (Throwable t) {
            // 这里必须 catch Throwable 并且【不能】再往外抛：
            // 调用方在另一个线程里等结果，异常抛出去没人接，前端会一直转圈到超时。
            log.warn("流式对话失败: {}", t.getMessage());
            handler.onError(t);
        }
    }

    private String endpoint() {
        String base = config.getBaseUrl() == null ? "" : config.getBaseUrl().trim();
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return base + "/chat/completions";
    }
}
