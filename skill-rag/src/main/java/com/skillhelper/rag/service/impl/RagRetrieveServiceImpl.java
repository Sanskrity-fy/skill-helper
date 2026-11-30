package com.skillhelper.rag.service.impl;

import com.skillhelper.rag.config.RagAiProperties;
import com.skillhelper.rag.service.RagRetrieveService;
import com.skillhelper.rag.service.model.RetrievedChunk;
import com.skillhelper.rag.store.MySqlEmbeddingStore;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.store.embedding.EmbeddingMatch;
import dev.langchain4j.store.embedding.EmbeddingSearchRequest;
import dev.langchain4j.store.embedding.filter.Filter;
import dev.langchain4j.store.embedding.filter.MetadataFilterBuilder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName RagRetrieveServiceImpl.java
 */

/**
 * 检索实现：问题向量化 → 余弦相似度取 topK → 按角色过滤 → 拼上下文。
 *
 * 三个值得说明的设计点：
 *
 * 1)【角色过滤用 langchain4j 的 Filter，而不是查库时 join】
 *    片段表只冗余了 doc_code，没冗余 role_scope。如果每次检索都 join 文档表，
 *    就等于每次都跑一次 SQL；而 role_scope 是文档的静态属性，
 *    在装载缓存时已经随切片一起进内存了。用 MetadataFilterBuilder 在内存里过滤，
 *    检索链路完全不碰数据库。
 *
 * 2)【为什么 Filter 用 「= ALL」 or 「contains 角色码」两个条件】
 *    role_scope 存的是 "ALL" 或 "customer,provider" 这种逗号串。
 *    用 containsString("provider") 能命中 "customer,provider"，
 *    而 "customer" / "provider" / "admin" 三个词互不为子串，不会误命中。
 *    这样比给每个角色开一列 scope_xxx 少三列，且加角色时不用改表。
 *
 * 3)【为什么要限制上下文总字数 maxContextChars】
 *    4 条 500 字片段约 2000 字，加上系统提示词和历史对话，
 *    一次提问的输入 token 会到 3000 左右。知识库文档改长之后这个数会继续涨，
 *    没有上限的话，某天改一份文档就能把单次调用成本翻几倍。
 */
@Slf4j
@Service
public class RagRetrieveServiceImpl implements RagRetrieveService {

    /** 多取几条再裁：给「按角色过滤掉一部分」和「总字数超限裁掉」留出余量 */
    private static final int FETCH_FACTOR = 4;
    /** 取回上限，防止把整个知识库都塞进提示词 */
    private static final int FETCH_MAX = 40;

    private final EmbeddingModel embeddingModel;
    private final MySqlEmbeddingStore embeddingStore;
    private final RagAiProperties properties;

    public RagRetrieveServiceImpl(EmbeddingModel embeddingModel,
                                  MySqlEmbeddingStore embeddingStore,
                                  RagAiProperties properties) {
        this.embeddingModel = embeddingModel;
        this.embeddingStore = embeddingStore;
        this.properties = properties;
    }

    @Override
    public List<RetrievedChunk> retrieve(String question, String roleCode,
                                         int topK, double minScore, int maxContextChars) {
        if (question == null || question.isBlank()) {
            return List.of();
        }
        int effectiveTopK = topK > 0 ? topK : properties.getRag().getTopK();
        int fetchSize = Math.min(FETCH_MAX, Math.max(effectiveTopK, effectiveTopK * FETCH_FACTOR));

        Embedding queryEmbedding = embeddingModel.embed(question).content();
        EmbeddingSearchRequest request = EmbeddingSearchRequest.builder()
                .queryEmbedding(queryEmbedding)
                .maxResults(fetchSize)
                .minScore(minScore)
                .filter(roleFilter(roleCode))
                .build();

        List<EmbeddingMatch<TextSegment>> matches = embeddingStore.search(request).matches();
        if (matches.isEmpty()) {
            return List.of();
        }

        List<RetrievedChunk> result = new ArrayList<>(effectiveTopK);
        int usedChars = 0;
        for (EmbeddingMatch<TextSegment> match : matches) {
            TextSegment segment = match.embedded();
            if (segment == null) {
                continue;
            }
            // 二次确认角色范围：Filter 走的是元数据，万一将来有人改了 metadata 的写法，
            // 这里还有一道兜底，避免管理员文档被买家看到
            String scope = segment.metadata().getString(MySqlEmbeddingStore.META_ROLE_SCOPE);
            if (!scopeAllows(scope, roleCode)) {
                continue;
            }

            String content = segment.text();
            int length = content == null ? 0 : content.length();
            if (usedChars + length > maxContextChars && !result.isEmpty()) {
                // 超限就停：后面的片段分数更低，先裁掉影响最小的
                break;
            }
            usedChars += length;
            result.add(new RetrievedChunk(
                    segment.metadata().getString(MySqlEmbeddingStore.META_DOC_CODE),
                    segment.metadata().getString(MySqlEmbeddingStore.META_DOC_NAME),
                    nullToZero(segment.metadata().getInteger(MySqlEmbeddingStore.META_CHUNK_INDEX)),
                    match.score(),
                    content));
            if (result.size() >= effectiveTopK) {
                break;
            }
        }
        return result;
    }

    @Override
    public int candidateCount() {
        return embeddingStore.cachedCount();
    }

    // ------------------------------------------------------------------
    // 内部
    // ------------------------------------------------------------------

    private Filter roleFilter(String roleCode) {
        String role = (roleCode == null || roleCode.isBlank()) ? "customer" : roleCode.trim();
        String all = "ALL";
        return MetadataFilterBuilder.metadataKey(MySqlEmbeddingStore.META_ROLE_SCOPE).isEqualTo(all)
                .or(MetadataFilterBuilder.metadataKey(MySqlEmbeddingStore.META_ROLE_SCOPE).containsString(role));
    }

    /** 与 roleFilter 同一套语义，用于二次确认 */
    private static boolean scopeAllows(String scope, String roleCode) {
        if (scope == null || scope.isBlank()) {
            return true;
        }
        if ("ALL".equalsIgnoreCase(scope.trim())) {
            return true;
        }
        String role = (roleCode == null || roleCode.isBlank()) ? "customer" : roleCode.trim();
        for (String item : scope.split(",")) {
            if (item.trim().equalsIgnoreCase(role)) {
                return true;
            }
        }
        return false;
    }

    private static int nullToZero(Integer value) {
        return value == null ? 0 : value;
    }
}
