package com.skillhelper.rag.llm;

import com.fasterxml.jackson.databind.JsonNode;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.request.ChatRequest;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName OpenAiChatProtocol.java
 */

/**
 * OpenAI 兼容协议的请求拼装 / 响应解析（对话模型共用）。
 *
 * 单独抽出来的原因：非流式和流式两个实现要拼的是同一个请求体、解析的是同一套字段，
 * 复制两份的结果一定是「改了非流式忘了改流式」，然后流式输出少一个字段都排查半天。
 * 这里只放纯函数，不持有状态，两个模型类各自调用。
 */
final class OpenAiChatProtocol {

    private OpenAiChatProtocol() {
    }

    /** 拼 /v1/chat/completions 的请求体 */
    static Map<String, Object> buildBody(ChatRequest request,
                                         String defaultModel,
                                         Double defaultTemperature,
                                         Integer defaultMaxTokens,
                                         boolean stream) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", pick(request.modelName(), defaultModel));
        body.put("messages", toMessages(request.messages()));
        // 优先级：单次请求显式指定的值 > yml 全局默认
        Double temperature = request.temperature() != null ? request.temperature() : defaultTemperature;
        if (temperature != null) {
            body.put("temperature", temperature);
        }
        Integer maxTokens = request.maxOutputTokens() != null ? request.maxOutputTokens() : defaultMaxTokens;
        if (maxTokens != null && maxTokens > 0) {
            body.put("max_tokens", maxTokens);
        }
        if (stream) {
            // 不加这个字段，上游会一次性返回完整结果，前端就看不到「一个字一个字冒出来」的效果
            body.put("stream", true);
        }
        return body;
    }

    /**
     * langchain4j 的消息模型 → OpenAI 的 {role, content}。
     *
     * 只映射 system / user / assistant 三种。本模块没有工具调用（function calling），
     * 所以遇到工具相关消息直接抛异常而不是静默丢弃——静默丢弃会让模型看到一段
     * 上下文缺失的对话，回答质量莫名其妙地变差，比报错更难查。
     */
    static List<Map<String, String>> toMessages(List<ChatMessage> messages) {
        List<Map<String, String>> result = new ArrayList<>();
        if (messages == null) {
            return result;
        }
        for (ChatMessage message : messages) {
            String role;
            String content;
            if (message instanceof SystemMessage systemMessage) {
                role = "system";
                content = systemMessage.text();
            } else if (message instanceof UserMessage userMessage) {
                role = "user";
                content = userMessage.singleText();
            } else if (message instanceof AiMessage aiMessage) {
                role = "assistant";
                content = aiMessage.text();
            } else {
                throw new UnsupportedOperationException(
                        "OpenAI 兼容客户端不支持的消息类型：" + message.getClass().getSimpleName());
            }
            Map<String, String> item = new LinkedHashMap<>();
            item.put("role", role);
            item.put("content", content == null ? "" : content);
            result.add(item);
        }
        return result;
    }

    /** 取非流式响应里的 choices[0].message.content */
    static String extractContent(JsonNode root) {
        JsonNode choices = root.path("choices");
        if (!choices.isArray() || choices.isEmpty()) {
            throw new LlmException("对话模型没有返回 choices：" + root.path("error").toString());
        }
        String content = choices.get(0).path("message").path("content").asText("");
        if (content.isBlank()) {
            throw new LlmException("对话模型返回了空内容（finish_reason="
                    + choices.get(0).path("finish_reason").asText("-") + "）");
        }
        return content;
    }

    /** 取流式帧里的 choices[0].delta.content；思考过程/角色帧返回 null */
    static String extractDelta(JsonNode root) {
        JsonNode choices = root.path("choices");
        if (!choices.isArray() || choices.isEmpty()) {
            // 有些厂商会在流的最后单独发一帧只带 usage 的包，这类没有 choices，直接忽略
            return null;
        }
        JsonNode delta = choices.get(0).path("delta");
        if (delta.isMissingNode()) {
            return null;
        }
        String content = delta.path("content").asText("");
        return content.isEmpty() ? null : content;
    }

    /** 取 usage；上游不返回时返回 null（不要瞎估一个数字写进库，宁可留 0） */
    static int[] extractUsage(JsonNode root) {
        JsonNode usage = root.path("usage");
        if (usage.isMissingNode() || !usage.isObject()) {
            return null;
        }
        return new int[]{
                usage.path("prompt_tokens").asInt(0),
                usage.path("completion_tokens").asInt(0)
        };
    }

    private static String pick(String first, String fallback) {
        return first != null && !first.isBlank() ? first : fallback;
    }
}
