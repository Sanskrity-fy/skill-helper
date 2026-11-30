package com.skillhelper.rag.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.skillhelper.rag.config.RagAiProperties;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.model.output.Response;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName OpenAiCompatibleEmbeddingModel.java
 */

/**
 * 把「任意 OpenAI 兼容的 /v1/embeddings 服务」适配成 langchain4j 的 {@link EmbeddingModel}。
 *
 * 为什么需要这一层：
 * RAG 链路里凡是 langchain4j 组件（后续可能接入的 EmbeddingStoreIngestor 等）都只认
 * EmbeddingModel 这个接口。实现它之后，向量模型换 provider 对上层完全透明，
 * 上层代码写的是 {@code embeddingModel.embedAll(segments)}，不知道底下是硅基流动还是本地 Ollama。
 *
 * 本类只实现 embedAll 一个抽象方法即可：接口里 embed(String) / embed(TextSegment)
 * 都是 default 方法，内部会转到 embedAll。dimension() 也给出显式实现，
 * 因为 langchain4j 默认实现是「先算一次才知道维度」，而我们配置里就有，没必要多花一次调用。
 */
@Slf4j
public class OpenAiCompatibleEmbeddingModel implements EmbeddingModel {

    private final LlmHttpClient http;
    private final RagAiProperties.Embedding config;

    public OpenAiCompatibleEmbeddingModel(LlmHttpClient http, RagAiProperties.Embedding config) {
        this.http = http;
        this.config = config;
    }

    @Override
    public Response<List<Embedding>> embedAll(List<TextSegment> segments) {
        if (segments == null || segments.isEmpty()) {
            return Response.from(List.of());
        }

        int batchSize = Math.max(1, config.getBatchSize());
        List<Embedding> all = new ArrayList<>(segments.size());
        for (int from = 0; from < segments.size(); from += batchSize) {
            int to = Math.min(segments.size(), from + batchSize);
            all.addAll(embedBatch(segments.subList(from, to)));
        }
        return Response.from(all);
    }

    @Override
    public int dimension() {
        return config.getDimension();
    }

    /** 供状态接口展示用，方便管理员确认当前连的是哪家服务 */
    public String describe() {
        return config.getModel() + " @ " + config.getBaseUrl();
    }

    // ==================================================================================
    // 内部实现
    // ==================================================================================

    /**
     * 一批送出去，失败且疑似「批量过大」时自动拆半分批重试。
     *
     * 为什么要这个自愈逻辑：不同厂商对单次 input 行数上限差别很大，
     * 而且上限值写在不同文档的不同角落：
     *   阿里云百炼 text-embedding-v4 —— 最多 10 行
     *   硅基流动 bge-m3             —— 上限更宽
     *   本地 Ollama                 —— 基本不限制
     * 如果只靠 yml 里的 batch-size 手配，换一家服务就会冷不丁报 400，
     * 而报错信息是一句英文参数校验，很难一眼看出是「批量太大」。
     * 这里遇到 400 就二分重试，最坏情况拆到单条，正确性不受影响，
     * 代价只是多几次请求 —— 而场景是「重建知识库」，本来就不追求极速。
     */
    private List<Embedding> embedBatch(List<TextSegment> batch) {
        try {
            return doEmbedBatch(batch);
        } catch (LlmException e) {
            if (batch.size() > 1 && e.getStatus() == 400) {
                int mid = batch.size() / 2;
                log.warn("向量化请求被拒绝（{}），按 {} + {} 拆批重试", e.getMessage(), mid, batch.size() - mid);
                List<Embedding> merged = new ArrayList<>(batch.size());
                merged.addAll(embedBatch(batch.subList(0, mid)));
                merged.addAll(embedBatch(batch.subList(mid, batch.size())));
                return merged;
            }
            throw e;
        }
    }

    private List<Embedding> doEmbedBatch(List<TextSegment> batch) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", config.getModel());
        body.put("input", batch.stream().map(TextSegment::text).toList());
        // 明确要求 float，否则部分服务默认返回 base64，解出来是乱码
        body.put("encoding_format", "float");

        JsonNode root = http.postJson(endpoint(), config.getApiKey(), body, config.getTimeoutSeconds());
        JsonNode data = root.path("data");
        if (!data.isArray() || data.isEmpty()) {
            throw new LlmException("向量模型没有返回向量数据：响应里缺 data 字段", 200, root.toString());
        }

        // 服务端不保证 data 的顺序和输入顺序一致，只保证每条带 index，
        // 所以必须按 index 回填，不能直接顺序读。
        Embedding[] slots = new Embedding[batch.size()];
        for (int i = 0; i < data.size(); i++) {
            JsonNode item = data.get(i);
            int index = item.path("index").isNumber() ? item.path("index").asInt() : i;
            if (index < 0 || index >= slots.length) {
                throw new LlmException("向量模型返回的 index 越界：" + index + "，本批共 " + slots.length + " 条");
            }
            JsonNode vectorNode = item.path("embedding");
            if (!vectorNode.isArray() || vectorNode.isEmpty()) {
                throw new LlmException("向量模型返回了空的 embedding（index=" + index + "）");
            }
            slots[index] = new Embedding(toFloatArray(vectorNode, index));
        }

        for (int i = 0; i < slots.length; i++) {
            if (slots[i] == null) {
                throw new LlmException("向量模型返回的结果不完整：第 " + i + " 条文本没有对应向量");
            }
        }
        return Arrays.asList(slots);
    }

    private float[] toFloatArray(JsonNode vectorNode, int index) {
        int size = vectorNode.size();
        // 维度不符必须当场报错。因为维度错了不会抛异常，而是后续余弦相似度算出
        // 一堆无意义的小数，检索结果「看起来有」但完全不准，那种 bug 极难排查。
        if (config.getDimension() != null && config.getDimension() > 0 && size != config.getDimension()) {
            throw new LlmException("向量维度不匹配：模型 " + config.getModel() + " 实际返回 " + size
                    + " 维，但配置 skillhelper.ai.embedding.dimension=" + config.getDimension()
                    + "。请把配置改成 " + size + " 后重建知识库。");
        }
        float[] vector = new float[size];
        for (int i = 0; i < size; i++) {
            vector[i] = (float) vectorNode.get(i).asDouble();
        }
        return vector;
    }

    private String endpoint() {
        String base = config.getBaseUrl() == null ? "" : config.getBaseUrl().trim();
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return base + "/embeddings";
    }
}
