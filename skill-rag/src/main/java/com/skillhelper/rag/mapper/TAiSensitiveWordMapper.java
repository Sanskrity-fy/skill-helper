package com.skillhelper.rag.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.skillhelper.rag.entity.TAiSensitiveWord;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TAiSensitiveWordMapper.java
 */

/** 违规词访问。全量词表在服务里缓存，增删改后由业务层主动失效缓存。 */
public interface TAiSensitiveWordMapper extends BaseMapper<TAiSensitiveWord> {
}
