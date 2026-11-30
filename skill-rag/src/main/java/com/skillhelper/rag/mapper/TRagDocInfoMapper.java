package com.skillhelper.rag.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.skillhelper.rag.entity.TRagDocInfo;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TRagDocInfoMapper.java
 */

/** 知识文档元信息访问。查询条件全部用 QueryWrapper 现拼，没有必须手写 SQL 的场景。 */
public interface TRagDocInfoMapper extends BaseMapper<TRagDocInfo> {
}
