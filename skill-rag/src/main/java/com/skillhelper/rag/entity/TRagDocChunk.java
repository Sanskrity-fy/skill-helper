package com.skillhelper.rag.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-09-30 15:19
 * @project skill-helper
 * @fileName TRagDocChunk.java
 */

/**
 * 文档切片 + 向量（t_rag_doc_chunk）——本项目「向量数据库」的物理载体。
 *
 * embedding 字段的存储格式（务必与 VectorCodec 保持一致）：
 *   float32 小端序裸字节串，长度 = dim * 4。
 *   不存 JSON 数组、不存字符串，原因见 sql/rag_v1.sql 里这张表的注释。
 *
 * 注意：本实体【不】把 embedding 映射成 byte[] 交给 MyBatis-Plus 自动查询。
 * 列表页、检索缓存构建都不需要每次都把几 MB 的向量捞出来，
 * 所以向量的读写都走 mapper 里的专用语句（selectVectorByIds / updateEmbedding），
 * 实体上的 embedding 字段只在需要显式读写时用。
 */
@Data
@TableName("t_rag_doc_chunk")
public class TRagDocChunk {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 所属文档 id */
    private Long docId;

    /** 冗余文档编码，检索命中后展示「参考来源」用 */
    private String docCode;

    /** 冗余文档名 */
    private String docName;

    /** 同一文档内从 0 开始的切片序号 */
    private Integer chunkIndex;

    /** 切片正文（含重叠上下文） */
    private String content;

    /** 正文汉字数 */
    private Integer charCount;

    /** 正文 MD5，增量重建时判断能否跳过 */
    private String contentHash;

    /** 向量字节串（float32 小端序） */
    private byte[] embedding;

    /** 向量维度 */
    private Integer dim;

    /** 向量 L2 模长，余弦检索时省一次计算 */
    private Double norm;

    /** 生成该向量的模型名 */
    private String embeddingModel;

    /** 0 待向量化 / 1 已完成 / 2 失败 */
    private Integer embeddingStatus;

    /** 失败原因 */
    private String failReason;

    /** 逻辑删除：0 未删除 / 1 已删除 */
    private Integer isDeleted;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
