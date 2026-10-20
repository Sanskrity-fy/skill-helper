package com.skillhelper.user.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.skillhelper.user.entity.TUser;
import org.apache.ibatis.annotations.Mapper;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-10-12 09:34
 * @project skill-helper
 * @fileName TuserMapper.java
 */

@Mapper
public interface TUserMapper extends BaseMapper<TUser> {
}