package com.skillhelper.order.mapper;

import com.skillhelper.order.entity.TOrderLog;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TOrderLogMapper.java
 */
@Mapper
public interface TOrderLogMapper {

    int insert(TOrderLog log);

    List<TOrderLog> selectByOrderId(@Param("orderId") Long orderId);
}
