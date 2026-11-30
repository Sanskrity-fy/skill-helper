package com.skillhelper.rag.service;

import com.skillhelper.rag.vo.IngestResultVo;
import com.skillhelper.rag.vo.RagChunkVo;
import com.skillhelper.rag.vo.RagDocVo;

import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName RagIngestService.java
 */

/**
 * 知识库向量化（文档 → 切分 → 向量化 → 落库）。
 *
 * 之所以单独成一个服务而不是塞进启动流程里：
 *   向量化会真的调用付费接口，必须能被管理员按需触发（改完文档点一次重建），
 *   也必须能被脚本调用（CI / 部署后初始化）。
 */
public interface RagIngestService {

    /** 重建全部知识文档。force=true 忽略内容哈希缓存，全量重新向量化（费钱，慎用） */
    List<IngestResultVo> ingestAll(boolean force);

    /** 重建单份文档 */
    IngestResultVo ingestOne(String docCode, boolean force);

    /** 管理端文档列表 */
    List<RagDocVo> listDocs();

    /** 某文档的切片清单（不含向量字节） */
    List<RagChunkVo> listChunks(Long docId);

    /** 已完成向量化的切片总数 */
    int countChunks();

    /** 知识文档总数 */
    int countDocs();

    /**
     * 最近一次向量化失败的原因；没有失败记录时返回 null。
     *
     * 为什么需要它：「切片数为 0」有两种完全不同的成因——
     *   1) 还没灌过（去点一次「重建知识库」就行）；
     *   2) 灌过了但全部失败（例如向量密钥无效、余额不足），点一百次重建也没用。
     * 这两种情况如果都只提示「知识库为空」，用户只会反复点重建，永远修不好。
     * 把真实失败原因（如「模型服务鉴权失败：Token is invalid.」）直接说出来，
     * 才能指向正确的修复动作。
     */
    String lastIngestFailure();
}
