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
 * @create 2026-09-30 15:20
 * @project skill-helper
 * @fileName TRagDocInfo.java
 */

/**
 * RAG 知识文档元信息（t_rag_doc_info）。
 *
 * 一个实体对应「一份 md 文件」，不直接存正文——正文被切成片段放在
 * {@link TRagDocChunk} 里。这张表只负责回答三个问题：
 *   这份文档是谁、能被哪些角色检索到、整体向量化成没成功。
 *
 * 刻意不加 @TableLogic：全项目统一做法是显式写 is_deleted = 0，
 * 混用两种软删风格会让「这条到底会不会被查出来」变成需要读实体才知道的事。
 */
@Data
@TableName("t_rag_doc_info")
public class TRagDocInfo {

    /** 主键 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 文档编码（唯一），取文件名去扩展名 */
    private String docCode;

    /** 文档展示名 */
    private String docName;

    /** 来源，如 classpath:docs/01-xxx.md */
    private String docSource;

    /** 一句话说明 */
    private String docDesc;

    /** 文档类型：FAQ / 规则 / 手册 */
    private String docType;

    /** 可检索角色范围：ALL 或 customer,provider,admin 的逗号组合 */
    private String roleScope;

    /** 每次重新向量化 +1 */
    private Integer version;

    /** 正文汉字数 */
    private Integer charCount;

    /** 已成功向量化的切片数 */
    private Integer chunkCount;

    /** 0 待向量化 / 1 已完成 / 2 失败 */
    private Integer parseStatus;

    /** 失败原因，仅 parseStatus=2 时有值 */
    private String failReason;

    /** 逻辑删除：0 未删除 / 1 已删除 */
    private Integer isDeleted;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
