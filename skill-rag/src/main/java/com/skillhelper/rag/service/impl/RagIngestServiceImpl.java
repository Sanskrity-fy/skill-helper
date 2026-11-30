package com.skillhelper.rag.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.skillhelper.common.exception.BizException;
import com.skillhelper.common.result.ResultCode;
import com.skillhelper.rag.config.RagAiProperties;
import com.skillhelper.rag.entity.TRagDocChunk;
import com.skillhelper.rag.entity.TRagDocInfo;
import com.skillhelper.rag.mapper.TRagDocChunkMapper;
import com.skillhelper.rag.mapper.TRagDocInfoMapper;
import com.skillhelper.rag.service.RagIngestService;
import com.skillhelper.rag.store.MySqlEmbeddingStore;
import com.skillhelper.rag.store.VectorCodec;
import com.skillhelper.rag.vo.IngestResultVo;
import com.skillhelper.rag.vo.RagChunkVo;
import com.skillhelper.rag.vo.RagDocVo;
import dev.langchain4j.data.document.Document;
import dev.langchain4j.data.document.DocumentSplitter;
import dev.langchain4j.data.document.Metadata;
import dev.langchain4j.data.document.splitter.DocumentSplitters;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Service;
import org.springframework.util.DigestUtils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName RagIngestServiceImpl.java
 */

/**
 * 知识库向量化实现。
 *
 * =====================================================================================
 * 切分策略（需求明确要求「上下文重叠 150 字符」）
 * =====================================================================================
 * 用 langchain4j 的 {@link DocumentSplitters#recursive(int, int)}：
 *   第一个参数 = 每段目标字符数（segment-size，配置 500），
 *   第二个参数 = 相邻片段的重叠字符数（overlap，配置 150）。
 *
 * recursive 的含义是「优先按段落切，段落太长再按行、按句子、按词、最后按字符切」，
 * 也就是尽量不把一个完整语义单元劈开。硬按固定长度每 500 字切一刀，
 * 会把「如果……那么……」这种跨句规则切成两半，两段都读不懂。
 *
 * 重叠的作用：每个片段都带上前后各 150 字，哪怕规则跨段，
 * 任意一个命中片段里都能读到完整的因果。代价是存储和向量化的量增加约 30%，
 * 对本项目的规模完全可以接受。
 *
 * =====================================================================================
 * 增量策略（为什么第二次重建几乎是瞬间完成）
 * =====================================================================================
 * 每段正文算一个 MD5 存进 content_hash。重建时：
 *   - 与新切出来的片段序号相同、哈希相同，且已有向量的 → 直接复用，不再调用向量接口；
 *   - 只有哈希变了（文档改动过的段落）或新增的段落才重新向量化。
 * 所以「改了一个小节」只会重算那 1~2 段，而不是全部几十段。既是省钱，也是省时间。
 *
 * 注意：这个策略依赖「段落序号稳定」。在文档中间插入一大段会导致后面所有段落的
 * 哈希都变（因为内容平移了），此时退化为全量重算——这是可接受的，不是 bug。
 */
@Slf4j
@Service
public class RagIngestServiceImpl implements RagIngestService {

    /** 文档目录的资源匹配式；用 classpath* 保证打成 jar 之后依然能读到 */
    private static final String DOC_PATTERN_TEMPLATE = "%s/*.md";

    private final TRagDocInfoMapper docInfoMapper;
    private final TRagDocChunkMapper chunkMapper;
    private final EmbeddingModel embeddingModel;
    private final MySqlEmbeddingStore embeddingStore;
    private final RagAiProperties properties;

    public RagIngestServiceImpl(TRagDocInfoMapper docInfoMapper,
                                TRagDocChunkMapper chunkMapper,
                                EmbeddingModel embeddingModel,
                                MySqlEmbeddingStore embeddingStore,
                                RagAiProperties properties) {
        this.docInfoMapper = docInfoMapper;
        this.chunkMapper = chunkMapper;
        this.embeddingModel = embeddingModel;
        this.embeddingStore = embeddingStore;
        this.properties = properties;
    }

    // ==================================================================================
    // 对外入口
    // ==================================================================================

    @Override
    public List<IngestResultVo> ingestAll(boolean force) {
        requireEmbeddingReady();
        List<Resource> resources = loadDocResources();
        if (resources.isEmpty()) {
            throw new BizException(ResultCode.RAG_EMPTY.getCode(),
                    "没有找到知识文档，请确认 " + properties.getRag().getDocsLocation() + " 下有 .md 文件");
        }
        List<IngestResultVo> results = new ArrayList<>(resources.size());
        for (Resource resource : resources) {
            String docCode = docCodeOf(resource);
            try {
                results.add(ingestResource(resource, docCode, force));
            } catch (Exception e) {
                // 单份文档失败不影响其它文档：批量重建时最怕「第 3 份报错，
                // 前两份白跑、后五份没跑」，那样连排查的基线都没有
                log.error("文档向量化失败: docCode={}, err={}", docCode, e.getMessage(), e);
                results.add(failResult(docCode, e.getMessage()));
            }
        }
        return results;
    }

    @Override
    public IngestResultVo ingestOne(String docCode, boolean force) {
        requireEmbeddingReady();
        if (docCode == null || docCode.isBlank()) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "文档编码不能为空");
        }
        Resource resource = findResource(docCode.trim());
        if (resource == null) {
            throw new BizException(ResultCode.NOT_FOUND.getCode(), "没有找到文档：" + docCode);
        }
        try {
            return ingestResource(resource, docCode.trim(), force);
        } catch (Exception e) {
            log.error("文档向量化失败: docCode={}", docCode, e);
            return failResult(docCode, e.getMessage());
        }
    }

    @Override
    public List<RagDocVo> listDocs() {
        List<TRagDocInfo> rows = docInfoMapper.selectList(new QueryWrapper<TRagDocInfo>()
                .eq("is_deleted", 0)
                .orderByAsc("doc_code"));
        List<RagDocVo> result = new ArrayList<>(rows.size());
        for (TRagDocInfo row : rows) {
            RagDocVo vo = new RagDocVo();
            vo.setId(row.getId());
            vo.setDocCode(row.getDocCode());
            vo.setDocName(row.getDocName());
            vo.setDocSource(row.getDocSource());
            vo.setDocDesc(row.getDocDesc());
            vo.setDocType(row.getDocType());
            vo.setRoleScope(row.getRoleScope());
            vo.setVersion(row.getVersion());
            vo.setCharCount(row.getCharCount());
            vo.setChunkCount(row.getChunkCount());
            vo.setParseStatus(row.getParseStatus());
            vo.setParseStatusLabel(parseStatusLabel(row.getParseStatus()));
            vo.setFailReason(row.getFailReason());
            vo.setUpdateTime(row.getUpdateTime());
            result.add(vo);
        }
        return result;
    }

    @Override
    public List<RagChunkVo> listChunks(Long docId) {
        if (docId == null) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "文档 id 不能为空");
        }
        List<TRagDocChunk> rows = chunkMapper.selectBriefByDocId(docId);
        List<RagChunkVo> result = new ArrayList<>(rows.size());
        for (TRagDocChunk row : rows) {
            RagChunkVo vo = new RagChunkVo();
            vo.setId(row.getId());
            vo.setChunkIndex(row.getChunkIndex());
            vo.setContent(row.getContent());
            vo.setCharCount(row.getCharCount());
            vo.setDim(row.getDim());
            vo.setNorm(row.getNorm());
            vo.setEmbeddingModel(row.getEmbeddingModel());
            vo.setEmbeddingStatus(row.getEmbeddingStatus());
            vo.setFailReason(row.getFailReason());
            result.add(vo);
        }
        return result;
    }

    @Override
    public int countChunks() {
        Long count = chunkMapper.selectCount(new QueryWrapper<TRagDocChunk>()
                .eq("is_deleted", 0)
                .eq("embedding_status", 1));
        return count == null ? 0 : count.intValue();
    }

    @Override
    public int countDocs() {
        Long count = docInfoMapper.selectCount(new QueryWrapper<TRagDocInfo>().eq("is_deleted", 0));
        return count == null ? 0 : count.intValue();
    }

    @Override
    public String lastIngestFailure() {
        // 取最近更新过的那条失败记录：每次重建都会刷新文档行的 update_time，
        // 所以排名第一的就是「当前配置下最新的报错」，不会拿几天前的旧错误误导人
        List<TRagDocInfo> rows = docInfoMapper.selectList(new QueryWrapper<TRagDocInfo>()
                .eq("is_deleted", 0)
                .eq("parse_status", 2)
                .orderByDesc("update_time")
                .last("limit 1"));
        if (rows.isEmpty()) {
            return null;
        }
        String reason = rows.get(0).getFailReason();
        return reason == null || reason.isBlank() ? "向量化失败（未记录原因）" : reason;
    }

    // ==================================================================================
    // 核心流程
    // ==================================================================================

    private IngestResultVo ingestResource(Resource resource, String docCode, boolean force) throws IOException {
        String text = new String(resource.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        if (text.isBlank()) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "文档内容为空：" + docCode);
        }
        String docName = resolveDocName(text, docCode);

        // ---------- 1. 文档行（先落库拿到 docId，切片要靠它关联） ----------
        TRagDocInfo doc = findDocRow(docCode);
        int nextVersion = doc == null ? 1 : (doc.getVersion() == null ? 1 : doc.getVersion() + 1);
        Long docId;
        if (doc == null) {
            TRagDocInfo created = new TRagDocInfo();
            created.setDocCode(docCode);
            created.setDocName(docName);
            created.setDocSource("classpath:" + relativePath(resource));
            created.setDocDesc(resolveDocDesc(text));
            created.setDocType(resolveDocType(docCode));
            created.setRoleScope(defaultRoleScope(docCode, docName));
            created.setVersion(nextVersion);
            created.setCharCount(0);
            created.setChunkCount(0);
            created.setParseStatus(0);
            created.setFailReason("");
            created.setIsDeleted(0);
            docInfoMapper.insert(created);
            docId = created.getId();
            log.info("新建知识文档: docCode={}, docId={}, roleScope={}",
                    docCode, docId, created.getRoleScope());
        } else {
            docId = doc.getId();
            // 只更新内容相关字段，刻意不动 role_scope：
            // 那是管理员在管理端调过的、或者按规则初始化好的授权范围，
            // 重建知识库属于「刷新内容」，不应该顺手把别人的授权改回去
            TRagDocInfo patch = new TRagDocInfo();
            patch.setId(docId);
            patch.setDocName(docName);
            patch.setVersion(nextVersion);
            patch.setCharCount(countChars(text));
            docInfoMapper.updateById(patch);
        }

        // ---------- 2. 切分 ----------
        DocumentSplitter splitter = DocumentSplitters.recursive(
                properties.getRag().getSegmentSize(), properties.getRag().getOverlap());
        List<TextSegment> rawSegments = splitter.split(Document.from(text));
        if (rawSegments.isEmpty()) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "文档切分后没有任何片段：" + docCode);
        }

        // 给每个片段挂上落库必需的元数据。docId / chunkIndex 是唯一键的一半，
        // 少了它们 MySqlEmbeddingStore 会拒绝写入（这是刻意的，见那个类的注释）
        //
        // 【关于 overlap】langchain4j 的 recursive 切分器虽然接受 overlap 参数，
        // 但它的重叠只在「单个段落超过上限、需要再往下切」时才生效。
        // 我们的业务文档都是正常段落，实际是「整段整段地打包」，
        // 相邻片段之间【没有】任何重叠（实测确认：chunk0 结尾与 chunk1 开头无重复内容）。
        // 需求明确要求「上下文重叠 150 字符」，所以这里补一道显式重叠。
        List<String> texts = applyOverlap(rawSegments, properties.getRag().getOverlap());
        List<TextSegment> segments = new ArrayList<>(texts.size());
        List<String> hashes = new ArrayList<>(texts.size());
        for (int i = 0; i < texts.size(); i++) {
            String content = texts.get(i);
            String hash = md5(content);
            hashes.add(hash);
            Metadata metadata = new Metadata()
                    .put(MySqlEmbeddingStore.META_DOC_ID, docId)
                    .put(MySqlEmbeddingStore.META_DOC_CODE, docCode)
                    .put(MySqlEmbeddingStore.META_DOC_NAME, docName)
                    .put(MySqlEmbeddingStore.META_CHUNK_INDEX, i)
                    .put(MySqlEmbeddingStore.META_CONTENT_HASH, hash);
            segments.add(TextSegment.from(content, metadata));
        }

        // ---------- 3. 比对已有切片，决定哪些要重新向量化 ----------
        Map<Integer, ReusableChunk> existingByIndex = new HashMap<>();
        for (TRagDocChunk old : chunkMapper.selectBriefByDocId(docId)) {
            if (old.getChunkIndex() == null) {
                continue;
            }
            // 只有「已成功向量化」的切片才允许被复用；
            // 上次失败的切片即使内容没变也要重算，否则它会一直卡在失败状态
            if (old.getEmbeddingStatus() != null && old.getEmbeddingStatus() == 1) {
                existingByIndex.put(old.getChunkIndex(),
                        new ReusableChunk(old.getContentHash(), old.getEmbeddingModel()));
            }
        }

        List<Integer> toEmbedIndexes = new ArrayList<>();
        for (int i = 0; i < segments.size(); i++) {
            if (force || !isReusable(existingByIndex.get(i), hashes.get(i))) {
                toEmbedIndexes.add(i);
            }
        }
        int reused = segments.size() - toEmbedIndexes.size();

        // ---------- 4. 向量化并写入 ----------
        if (!toEmbedIndexes.isEmpty()) {
            List<TextSegment> pending = new ArrayList<>(toEmbedIndexes.size());
            for (Integer index : toEmbedIndexes) {
                pending.add(segments.get(index));
            }
            List<Embedding> embeddings = embeddingModel.embedAll(pending).content();
            if (embeddings == null || embeddings.size() != pending.size()) {
                throw new BizException(ResultCode.AI_CALL_FAILED.getCode(),
                        "向量模型返回数量与请求不一致：期望 " + pending.size()
                                + "，实际 " + (embeddings == null ? 0 : embeddings.size()));
            }

            List<TRagDocChunk> rows = new ArrayList<>(pending.size());
            for (int i = 0; i < pending.size(); i++) {
                TextSegment segment = pending.get(i);
                Embedding embedding = embeddings.get(i);
                float[] vector = embedding.vector();

                TRagDocChunk row = new TRagDocChunk();
                row.setDocId(docId);
                row.setDocCode(docCode);
                row.setDocName(docName);
                row.setChunkIndex(segment.metadata().getInteger(MySqlEmbeddingStore.META_CHUNK_INDEX));
                row.setContent(segment.text());
                row.setCharCount(countChars(segment.text()));
                row.setContentHash(hashOf(segment));
                row.setEmbedding(VectorCodec.toBytes(vector));
                row.setDim(vector.length);
                row.setNorm(VectorCodec.norm(vector));
                row.setEmbeddingModel(properties.getEmbedding().getModel());
                row.setEmbeddingStatus(1);
                row.setFailReason("");
                row.setIsDeleted(0);
                rows.add(row);
            }
            chunkMapper.upsertBatch(rows);
        }

        // ---------- 5. 文档变短时清理尾部残留 ----------
        // 这些行是上一版文档的内容，逻辑删除等于「当它不存在」，留着既占空间，
        // 也可能被某些按 docId 统计的地方算进去
        chunkMapper.deleteByDocIdFromIndex(docId, segments.size());

        // ---------- 6. 收尾 ----------
        TRagDocInfo done = new TRagDocInfo();
        done.setId(docId);
        done.setDocName(docName);
        done.setCharCount(countChars(text));
        done.setChunkCount(segments.size());
        done.setParseStatus(1);
        done.setFailReason("");
        docInfoMapper.updateById(done);

        embeddingStore.invalidate();

        IngestResultVo vo = new IngestResultVo();
        vo.setDocCode(docCode);
        vo.setDocName(docName);
        vo.setTotalChunks(segments.size());
        vo.setEmbeddedChunks(toEmbedIndexes.size());
        vo.setReusedChunks(reused);
        vo.setStatus(1);
        vo.setMessage("切分 " + segments.size() + " 段，新向量化 " + toEmbedIndexes.size()
                + " 段，复用 " + reused + " 段");
        log.info("文档向量化完成: {} -> {}", docCode, vo.getMessage());
        return vo;
    }

    // ==================================================================================
    // 内部工具
    // ==================================================================================

    private void requireEmbeddingReady() {
        if (!properties.embeddingReady()) {
            throw new BizException(ResultCode.AI_NOT_READY.getCode(),
                    "向量模型未配置：请在 application-dev-secret.yml 里填写 ai.embedding-api-key，"
                            + "并确认 skillhelper.ai.embedding.base-url / model 正确");
        }
    }

    private List<Resource> loadDocResources() {
        try {
            String location = properties.getRag().getDocsLocation();
            String pattern = String.format(DOC_PATTERN_TEMPLATE, location);
            Resource[] resources = new PathMatchingResourcePatternResolver().getResources(pattern);
            List<Resource> list = new ArrayList<>(Arrays.asList(resources));
            // 按文件名排序，保证每次重建的顺序一致（日志、结果列表可对比）
            list.sort(Comparator.comparing(r -> String.valueOf(r.getFilename())));
            return list;
        } catch (IOException e) {
            throw new BizException(ResultCode.FAIL.getCode(), "读取知识文档目录失败：" + e.getMessage());
        }
    }

    private Resource findResource(String docCode) {
        for (Resource resource : loadDocResources()) {
            if (docCode.equals(docCodeOf(resource))) {
                return resource;
            }
        }
        return null;
    }

    /** 文件名去扩展名就是文档编码，如 01-平台交易流程与订单状态 */
    private static String docCodeOf(Resource resource) {
        String filename = resource.getFilename();
        if (filename == null) {
            return "unknown";
        }
        int dot = filename.lastIndexOf('.');
        return dot > 0 ? filename.substring(0, dot) : filename;
    }

    /** 文档名取 markdown 首个一级标题；没有就用编码 */
    private static String resolveDocName(String text, String docCode) {
        for (String line : text.split("\\R")) {
            String trimmed = line.trim();
            if (trimmed.startsWith("# ")) {
                return trimmed.substring(2).trim();
            }
            if (!trimmed.isEmpty()) {
                break;
            }
        }
        return docCode;
    }

    /** 文档描述取正文第一段非标题文字，截断 200 字 */
    private static String resolveDocDesc(String text) {
        boolean titleSkipped = false;
        for (String line : text.split("\\R")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            if (trimmed.startsWith("#") && !titleSkipped) {
                titleSkipped = true;
                continue;
            }
            if (trimmed.startsWith("#")) {
                continue;
            }
            return trimmed.length() <= 200 ? trimmed : trimmed.substring(0, 200) + "...";
        }
        return "";
    }

    private static String resolveDocType(String docCode) {
        if (docCode.startsWith("08")) {
            return "手册";
        }
        if (docCode.startsWith("05") || docCode.startsWith("06")) {
            return "规则";
        }
        return "FAQ";
    }

    /**
     * 文档默认的可检索角色范围。
     *
     * 规则很朴素：运营手册只给管理员看，其余对所有角色开放。
     * 为什么用「文件名/标题关键词」而不是给每份文档写一份配置：
     *   文档就这 8 份，且命名本身已经说明了它的读者；
     *   真需要调整时，管理员在数据库里改 role_scope 即可，
     *   而重建时本方法只在「首次插入」生效，不会覆盖人工调整过的值。
     */
    private static String defaultRoleScope(String docCode, String docName) {
        String name = docName == null ? "" : docName;
        if (docCode.startsWith("08") || name.contains("管理员") || name.contains("运营")) {
            return "admin";
        }
        return "ALL";
    }

    private TRagDocInfo findDocRow(String docCode) {
        return docInfoMapper.selectOne(new QueryWrapper<TRagDocInfo>()
                .eq("doc_code", docCode)
                .eq("is_deleted", 0)
                .last("limit 1"));
    }

    private String relativePath(Resource resource) {
        String filename = resource.getFilename();
        String base = properties.getRag().getDocsLocation();
        if (base.startsWith("classpath:")) {
            base = base.substring("classpath:".length());
        }
        while (base.startsWith("/")) {
            base = base.substring(1);
        }
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return base + "/" + (filename == null ? "" : filename);
    }

    private static String hashOf(TextSegment segment) {
        return segment.metadata().getString(MySqlEmbeddingStore.META_CONTENT_HASH);
    }

    /**
     * 判断某个切片能否复用已有向量（不重新调用向量模型）。
     *
     * 两个条件必须同时满足：
     *   1) 内容哈希一致 —— 文档这一段没被改过；
     *   2) 生成那个向量的模型 == 当前配置的模型。
     *
     * 第 2 条是踩过坑之后加的：换向量模型时（比如从 bge-m3 换成 text-embedding-v4），
     * 文档内容一个字没变，所以哈希全部一致，如果只比哈希就会把这些切片全部「复用」，
     * 结果是库里同时存在两套不同模型产生的向量。它们维度可能都是 1024，
     * 代码不会报错，余弦相似度也能算出一个数字 —— 但那个数字毫无意义，
     * 表现为「检索结果看起来有，但答非所问」，属于最难排查的一类问题。
     * 把模型名纳入判断后，换模型时首次重建会自动全量重算，不需要人工记得点「强制重建」。
     */
    private boolean isReusable(ReusableChunk existing, String newHash) {
        if (existing == null || newHash == null) {
            return false;
        }
        if (!newHash.equals(existing.contentHash())) {
            return false;
        }
        String currentModel = properties.getEmbedding().getModel();
        return existing.embeddingModel() != null && existing.embeddingModel().equals(currentModel);
    }

    /** 库里已有切片的「可复用判据」 */
    private record ReusableChunk(String contentHash, String embeddingModel) {
    }

    /**
     * 给相邻片段加「上下文重叠」。
     *
     * 规则：第 i 段（i &gt; 0）在开头拼接第 i-1 段【原始正文】的最后 overlap 个字符。
     *
     * 为什么取原始正文而不是「已经拼过重叠的前一段」：
     *   否则重叠会层层累积 —— 第 20 段的开头会带上前 19 段的所有尾巴，
     *   上下文迅速膨胀，而且大部分是与本段无关的内容，反而干扰检索相似度。
     *
     * 为什么要做这件事（langchain4j 自带 overlap 为什么不够）：
     *   langchain4j 的 HierarchicalDocumentSplitter 里的 overlap 只在
     *   「单个段落超长、需要继续按句子/词/字符二次切分」时才用于衔接子片段。
     *   我们的文档段落都不超长，最终是「整段打包」，实测相邻片段零重叠。
     *   需求要求的是「任何两个相邻片段都带 150 字重叠」，所以必须显式补。
     *
     * 效果：命中任意一段时，模型都能读到本段开头前 150 字的上下文，
     * 对于「如果……那么……」这类跨段落的规则尤其重要 ——
     * 否则后半段单独被检索出来时，读者不知道这个「那么」是接哪句的。
     */
    private static List<String> applyOverlap(List<TextSegment> rawSegments, Integer overlap) {
        int size = overlap == null ? 0 : Math.max(0, overlap);
        List<String> originals = new ArrayList<>(rawSegments.size());
        for (TextSegment segment : rawSegments) {
            originals.add(segment.text());
        }
        if (size == 0 || originals.size() <= 1) {
            return originals;
        }

        List<String> result = new ArrayList<>(originals.size());
        for (int i = 0; i < originals.size(); i++) {
            String current = originals.get(i);
            if (i == 0) {
                result.add(current);
                continue;
            }
            String previous = originals.get(i - 1);
            String context = previous.length() <= size
                    ? previous
                    : previous.substring(previous.length() - size);
            // 用换行分隔，避免上一段的最后一个字和本段第一个字连成一个词，
            // 让模型（和阅读片段的人）能看出这是两段拼接的
            result.add(context + "\n" + current);
        }
        return result;
    }

    private static String md5(String text) {
        return DigestUtils.md5DigestAsHex(text.getBytes(StandardCharsets.UTF_8));
    }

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

    private static String parseStatusLabel(Integer status) {
        if (status == null) {
            return "未知";
        }
        return switch (status) {
            case 1 -> "已完成";
            case 2 -> "失败";
            default -> "待向量化";
        };
    }

    private IngestResultVo failResult(String docCode, String message) {
        // 把失败也写进库：管理员下次打开管理页就能看到「上次为什么没成功」，
        // 而不是只能在日志里翻
        TRagDocInfo doc = findDocRow(docCode);
        if (doc != null) {
            TRagDocInfo patch = new TRagDocInfo();
            patch.setId(doc.getId());
            patch.setParseStatus(2);
            patch.setFailReason(truncate(message, 500));
            docInfoMapper.updateById(patch);
            chunkMapper.markEmbeddingFailed(doc.getId(), truncate(message, 500));
        }
        IngestResultVo vo = new IngestResultVo();
        vo.setDocCode(docCode);
        vo.setDocName(doc == null ? docCode : doc.getDocName());
        vo.setTotalChunks(0);
        vo.setEmbeddedChunks(0);
        vo.setReusedChunks(0);
        vo.setStatus(2);
        vo.setMessage(truncate(message, 500));
        return vo;
    }

    private static String truncate(String text, int max) {
        if (text == null) {
            return "";
        }
        return text.length() <= max ? text : text.substring(0, max);
    }
}
