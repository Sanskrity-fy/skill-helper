package com.skillhelper.rag.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.skillhelper.rag.entity.TRagDocChunk;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TRagDocChunkMapper.java
 */

/**
 * 文档切片与向量的数据访问。
 *
 * 大部分查询用 MyBatis-Plus 的 QueryWrapper 就够了，这里只放三类必须手写 SQL 的场景：
 *   1) upsertBatch —— 批量「有则更新、无则插入」。
 *      用 INSERT ... ON DUPLICATE KEY UPDATE 一次搞定，避免「先 select 再 insert/update」
 *      产生的竞态，也避免 500 个片段发 500 条 SQL；
 *   2) selectCandidates —— 检索缓存的全量装载。
 *      明确只查需要的列（含 embedding、不含 update_time 之类的噪声列），
 *      因为这是唯一一个会把几 MB 二进制一次读出来的语句，列越少启动越快；
 *   3) deleteByDocIdFromIndex —— 文档变短后清理尾部多余切片。
 *      物理删除，不是逻辑删除：这些行是「上一版文档的残留」，
 *      留着既占空间又可能被误当成有效知识，没有保留价值。
 */
public interface TRagDocChunkMapper extends BaseMapper<TRagDocChunk> {

    /**
     * 批量写入或更新切片。
     *
     * 冲突键是 uk_doc_chunk(doc_id, chunk_index)：
     * 同一份文档的第 N 段永远只有一行，重复向量化不会产生重复数据。
     */
    int upsertBatch(@Param("list") List<TRagDocChunk> chunks);

    /** 物理删除指定文档中 chunk_index >= fromIndex 的切片（文档变短时清理尾部） */
    int deleteByDocIdFromIndex(@Param("docId") Long docId, @Param("fromIndex") int fromIndex);

    /** 物理删除指定文档的全部切片（强制全量重建时用） */
    int deleteByDocId(@Param("docId") Long docId);

    /**
     * 一次性取出所有可用于检索的切片（含向量字节串）。
     *
     * 只取 embedding_status=1 且 is_deleted=0：
     * 向量化失败的切片即使正文有意义，也没有向量可比，进了候选集只会白算一遍。
     */
    List<TRagDocChunk> selectCandidates();

    /** 查某文档的切片清单（不含 embedding，避免管理端列表页拉几十 MB 二进制） */
    List<TRagDocChunk> selectBriefByDocId(@Param("docId") Long docId);

    /** 把某文档下所有「未完成」的切片标记为失败，用于整批向量化失败时统一落状态 */
    int markEmbeddingFailed(@Param("docId") Long docId, @Param("reason") String reason);
}
