package com.skillhelper.order.mapper;

import com.skillhelper.order.entity.TOrderItem;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TOrderItemMapper.java
 */
@Mapper
public interface TOrderItemMapper {

    int insert(TOrderItem item);

    /** 订单详情：按订单 id 查明细 */
    List<TOrderItem> selectByOrderId(@Param("orderId") Long orderId);

    /**
     * 列表场景：一次查出多个订单的明细，再按 orderId 分组。
     * 不这么做就是一页 10 个订单查 10 次（N+1）。
     */
    List<TOrderItem> selectByOrderIds(@Param("orderIds") List<Long> orderIds);
}
