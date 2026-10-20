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
@Data
@TableName("t_rag_doc_info")
public class TRagDocInfo {
    /*主键id*/
    @TableId(type = IdType.AUTO)
    private Long id;

    /*文档名称*/
    private String docName;

    /*文档文件地址*/
    private String docUrl;

    /*文档描述*/
    private String docDesc;

    /*状态(0待解析 1解析完成 2解析失败)*/
    private Integer parseStatus;

    /*逻辑删除(0 未删除 1 已删除)*/
    private Integer isDeleted;

    /*创建时间*/
    private LocalDateTime createTime;

    /*更新时间*/
    private LocalDateTime updateTime;
}