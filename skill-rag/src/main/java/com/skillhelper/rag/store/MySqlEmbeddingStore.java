package com.skillhelper.rag.store;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.skillhelper.rag.entity.TRagDocChunk;
import com.skillhelper.rag.entity.TRagDocInfo;
import com.skillhelper.rag.mapper.TRagDocChunkMapper;
import com.skillhelper.rag.mapper.TRagDocInfoMapper;
import dev.langchain4j.data.document.Metadata;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.store.embedding.EmbeddingMatch;
import dev.langchain4j.store.embedding.EmbeddingSearchRequest;
import dev.langchain4j.store.embedding.EmbeddingSearchResult;
import dev.langchain4j.store.embedding.EmbeddingStore;
import dev.langchain4j.store.embedding.filter.Filter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName MySqlEmbeddingStore.java
 */

/**
 * 用 MySQL 实现的 langchain4j {@link EmbeddingStore} —— 本项目「向量数据库」的主体。
 *
 * =====================================================================================
 * 一、为什么不用 Milvus / Qdrant / pgvector / Redis Stack
 * =====================================================================================
 * 1) 环境成本：答辩机器上只需要已经装好的 MySQL 8.0。多装一套向量库就多一个
 *    「装不上 / 没启动 / 版本不对就演示不了」的失败点；
 * 2) 数据量对得上：知识库是 8 份业务文档，切完约 300~500 个片段。
 *    500 × 1024 维 float32 ≈ 2MB，全量放内存做暴力点积是毫秒级；
 *    这个规模上专业向量库（含 HNSW 索引）的检索优势根本体现不出来；
 * 3) 教学价值：暴力检索的相似度计算完全可见可打印，答辩时能指着代码说清
 *    「为什么这条排在前面」，而不是「向量库内部用了 HNSW，具体不清楚」。
 *
 * MySQL 8.0 没有原生 VECTOR 类型和向量索引（那是 MySQL 9 的特性），所以：
 *   向量存 LONGBLOB，相似度在 Java 里算。将来数据量涨到十万级，
 *   只要把本类换成 Milvus 实现即可，上层（RagRetrieveService）一行不用改——
 *   这正是「面向 EmbeddingStore 接口编程」带来的好处。
 *
 * =====================================================================================
 * 二、为什么全量缓存
 * =====================================================================================
 * 每条提问都要跟全部片段比一次。如果每次都 select 500 行 LONGBLOB，
 * 光网络和反序列化就是几十毫秒，比计算本身还贵。
 * 所以把「可检索片段 + 向量」一次性装进内存，之后每次检索纯内存计算。
 *
 * 缓存失效策略（刻意做得简单而明确，而不是搞 TTL 猜谜）：
 *   - 任何写入 / 重建 / 删除后调用 {@link #invalidate()} 精确失效；
 *   - Redis 里放一个版本号，多实例部署时别的实例重建后本实例也能感知
 *     （由 RagIngestService 负责，本类只提供 invalidate）。
 * 不用「每隔 N 秒自动过期重载」：那会让重建完成后有一段「新旧混用」的窗口，
 * 检索结果不可复现，排查问题极其难受。
 *
 * =====================================================================================
 * 三、关于 add 系列方法里为什么有两个抛 UnsupportedOperationException
 * =====================================================================================
 * {@code add(Embedding)} 和 {@code add(String, Embedding)} 不带任何元数据，
 * 我们不知道这个向量属于哪份文档、第几段，根本没法落库到 t_rag_doc_chunk。
 * 硬塞一个 doc_id=0 的孤儿行，只会在检索时变成查不出出处的脏数据。
 * 所以显式抛出并说明原因，而不是返回一个假 id 假装成功。
 * 真正被使用的是 {@code addAll(embeddings, segments)}，langchain4j 官方的
 * EmbeddingStoreIngestor 走的也是它。
 */
@Slf4j
@Component
public class MySqlEmbeddingStore implements EmbeddingStore<TextSegment> {

    /** 元数据键：这些 key 是 addAll 落库的必需信息，缺一个就无法确定写到哪一行 */
    public static final String META_DOC_ID = "doc_id";
    public static final String META_DOC_CODE = "doc_code";
    public static final String META_DOC_NAME = "doc_name";
    public static final String META_CHUNK_INDEX = "chunk_index";
    public static final String META_CONTENT_HASH = "content_hash";
    /** 角色范围冗余进元数据，供 Filter 使用（Filter 只能看 Metadata，拿不到数据库） */
    public static final String META_ROLE_SCOPE = "role_scope";

    private final TRagDocChunkMapper chunkMapper;
    private final TRagDocInfoMapper docInfoMapper;

    /** 缓存本体。volatile + 整体替换（而不是原地增删）保证检索线程不会看到半个集合 */
    private volatile List<CachedChunk> cache;
    /** 记录上次装载时间，状态接口用 */
    private volatile long loadedAt;

    private final Object reloadLock = new Object();

    public MySqlEmbeddingStore(TRagDocChunkMapper chunkMapper, TRagDocInfoMapper docInfoMapper) {
        this.chunkMapper = chunkMapper;
        this.docInfoMapper = docInfoMapper;
    }

    // ==================================================================================
    // 写入
    // ==================================================================================

    @Override
    public String add(Embedding embedding, TextSegment segment) {
        List<String> ids = addAll(List.of(embedding), List.of(segment));
        return ids.isEmpty() ? null : ids.get(0);
    }

    @Override
    public List<String> addAll(List<Embedding> embeddings, List<TextSegment> segments) {
        if (embeddings == null || segments == null || embeddings.isEmpty()
                || embeddings.size() != segments.size()) {
            throw new IllegalArgumentException("addAll 要求 embeddings 与 segments 数量一致且非空");
        }

        List<TRagDocChunk> rows = new ArrayList<>(segments.size());
        List<String> ids = new ArrayList<>(segments.size());
        for (int i = 0; i < segments.size(); i++) {
            TextSegment segment = segments.get(i);
            Metadata metadata = segment.metadata();
            Long docId = metadata.getLong(META_DOC_ID);
            if (docId == null) {
                throw new IllegalArgumentException(
                        "TextSegment 缺少元数据 " + META_DOC_ID + "，无法确定切片属于哪份文档");
            }
            String docCode = metadata.getString(META_DOC_CODE);
            Integer chunkIndex = metadata.getInteger(META_CHUNK_INDEX);
            if (chunkIndex == null) {
                throw new IllegalArgumentException(
                        "TextSegment 缺少元数据 " + META_CHUNK_INDEX + "，无法确定切片序号");
            }

            Embedding embedding = embeddings.get(i);
            float[] vector = embedding.vector();
            TRagDocChunk row = new TRagDocChunk();
            row.setDocId(docId);
            row.setDocCode(docCode == null ? "" : docCode);
            row.setDocName(nullToEmpty(metadata.getString(META_DOC_NAME)));
            row.setChunkIndex(chunkIndex);
            row.setContent(segment.text());
            row.setCharCount(countChars(segment.text()));
            row.setContentHash(nullToEmpty(metadata.getString(META_CONTENT_HASH)));
            row.setEmbedding(VectorCodec.toBytes(vector));
            row.setDim(vector.length);
            row.setNorm(VectorCodec.norm(vector));
            row.setEmbeddingModel("");   // 由调用方在 metadata 里给模型名时覆盖
            row.setEmbeddingStatus(1);
            row.setFailReason("");
            row.setIsDeleted(0);
            rows.add(row);
            ids.add(docCode + "#" + chunkIndex);
        }

        // 分批写：一次塞几百行 LONGBLOB 的 INSERT 会超过 max_allowed_packet
        // （MySQL 默认 64MB，但连接池/驱动也可能有更低的上限），200 行一批比较稳。
        int batch = 200;
        for (int from = 0; from < rows.size(); from += batch) {
            int to = Math.min(rows.size(), from + batch);
            chunkMapper.upsertBatch(rows.subList(from, to));
        }
        invalidate();
        return ids;
    }

    @Override
    public String add(Embedding embedding) {
        throw new UnsupportedOperationException(
                "MySqlEmbeddingStore 必须同时提供 TextSegment 才能落库："
                        + "没有元数据就无法确定切片属于哪份文档。请改用 addAll(embeddings, segments)。");
    }

    @Override
    public void add(String id, Embedding embedding) {
        throw new UnsupportedOperationException(
                "MySqlEmbeddingStore 不支持按外部指定 id 写入：主键由数据库自增，"
                        + "业务唯一键是 (doc_id, chunk_index)。请改用 addAll(embeddings, segments)。");
    }

    @Override
    public List<String> addAll(List<Embedding> embeddings) {
        throw new UnsupportedOperationException(
                "MySqlEmbeddingStore 必须同时提供 TextSegment 才能落库。请改用 addAll(embeddings, segments)。");
    }

    // ==================================================================================
    // 检索
    // ==================================================================================

    @Override
    public EmbeddingSearchResult<TextSegment> search(EmbeddingSearchRequest request) {
        if (request == null || request.queryEmbedding() == null) {
            return new EmbeddingSearchResult<>(List.of());
        }
        List<CachedChunk> candidates = candidates();
        if (candidates.isEmpty()) {
            return new EmbeddingSearchResult<>(List.of());
        }

        float[] query = request.queryEmbedding().vector();
        double queryNorm = VectorCodec.norm(query);
        int maxResults = request.maxResults() > 0 ? request.maxResults() : 5;
        double minScore = request.minScore();
        Filter filter = request.filter();

        List<EmbeddingMatch<TextSegment>> hits = new ArrayList<>();
        for (CachedChunk candidate : candidates) {
            double score = VectorCodec.cosine(query, queryNorm, candidate.vector(), candidate.norm());
            if (score < minScore) {
                continue;
            }
            TextSegment segment = candidate.toSegment();
            // Filter 只能看 Metadata，所以 role_scope 之类「文档层面的属性」必须冗余在切片元数据里
            if (filter != null && !filter.test(segment.metadata())) {
                continue;
            }
            hits.add(new EmbeddingMatch<>(score, String.valueOf(candidate.id()),
                    new Embedding(candidate.vector()), segment));
        }

        hits.sort(Comparator.comparingDouble(EmbeddingMatch<TextSegment>::score).reversed());
        if (hits.size() > maxResults) {
            hits = new ArrayList<>(hits.subList(0, maxResults));
        }
        return new EmbeddingSearchResult<>(hits);
    }

    // ==================================================================================
    // 缓存管理
    // ==================================================================================

    /** 精确失效：任何写入后调用 */
    public void invalidate() {
        cache = null;
    }

    /** 已缓存的候选切片数，状态接口展示用 */
    public int cachedCount() {
        List<CachedChunk> current = cache;
        return current == null ? 0 : current.size();
    }

    /** 上次装载时间戳（毫秒），0 表示还没装载过 */
    public long loadedAt() {
        return loadedAt;
    }

    private List<CachedChunk> candidates() {
        List<CachedChunk> current = cache;
        if (current != null) {
            return current;
        }
        return load();
    }

    /**
     * 从数据库装载候选切片。
     *
     * 双重检查加锁：多个请求同时发现缓存为空时，只让一个线程去查库，
     * 其他线程等它查完直接用结果。否则并发首问会打出一堆重复的全表查询。
     */
    private List<CachedChunk> load() {
        synchronized (reloadLock) {
            List<CachedChunk> current = cache;
            if (current != null) {
                return current;
            }
            long start = System.currentTimeMillis();

            // 先取文档的角色范围。切片表只冗余了 doc_code，没有冗余 role_scope，
            // 装载时 join 一次内存 Map 比检索时每条都查文档表划算得多。
            Map<String, String> scopeByDocCode = new HashMap<>();
            List<TRagDocInfo> docs = docInfoMapper.selectList(
                    new QueryWrapper<TRagDocInfo>().eq("is_deleted", 0).select("doc_code", "role_scope"));
            for (TRagDocInfo doc : docs) {
                scopeByDocCode.put(doc.getDocCode(), doc.getRoleScope());
            }

            List<TRagDocChunk> rows = chunkMapper.selectCandidates();
            List<CachedChunk> loaded = new ArrayList<>(rows.size());
            int broken = 0;
            for (TRagDocChunk row : rows) {
                float[] vector = VectorCodec.toFloats(row.getEmbedding());
                if (vector == null) {
                    broken++;
                    continue;
                }
                loaded.add(new CachedChunk(
                        row.getId(),
                        row.getDocCode(),
                        row.getDocName(),
                        row.getChunkIndex() == null ? 0 : row.getChunkIndex(),
                        row.getContent(),
                        scopeByDocCode.getOrDefault(row.getDocCode(), "ALL"),
                        vector,
                        // norm 列可能因为历史数据是 0，这里兜一层：为 0 就现算
                        row.getNorm() == null || row.getNorm() <= 0D ? VectorCodec.norm(vector) : row.getNorm()
                ));
            }
            if (broken > 0) {
                log.warn("有 {} 条切片的 embedding 字段无法解析成 float[]，已跳过", broken);
            }

            cache = loaded;
            loadedAt = System.currentTimeMillis();
            log.info("向量库装载完成：{} 条切片，耗时 {} ms", loaded.size(), System.currentTimeMillis() - start);
            return loaded;
        }
    }

    // ==================================================================================
    // 内部数据结构
    // ==================================================================================

    /**
     * 内存里的一个候选切片。
     *
     * 用 record 而不是实体类：它不可变、只在检索链路上流转，
     * 且 Java 21 的 record 内存布局比带一堆 setter 的 POJO 更紧凑
     * （500 个对象的字段数不少，省一点是好的）。
     */
    public record CachedChunk(long id,
                              String docCode,
                              String docName,
                              int chunkIndex,
                              String content,
                              String roleScope,
                              float[] vector,
                              double norm) {

        TextSegment toSegment() {
            Metadata metadata = new Metadata()
                    .put(META_DOC_CODE, docCode == null ? "" : docCode)
                    .put(META_DOC_NAME, docName == null ? "" : docName)
                    .put(META_CHUNK_INDEX, chunkIndex)
                    .put(META_ROLE_SCOPE, roleScope == null ? "ALL" : roleScope);
            return TextSegment.from(content == null ? "" : content, metadata);
        }
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    /** 统计汉字数（与文档表 char_count 口径一致：不含空白） */
    private static int countChars(String text) {
        if (text == null) {
            return 0;
        }
        int count = 0;
        for (int i = 0; i < text.length(); i++) {
            if (!Character.isWhitespace(text.charAt(i))) {
                count++;
            }
        }
        return count;
    }
}
