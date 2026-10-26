package com.skillhelper.order.mapper;

import com.skillhelper.order.entity.TOrderAddress;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-01-15 10:00
 * @project skill-helper
 * @fileName TOrderAddressMapper.java
 */
/**
 * 订单地址快照 Mapper。
 *
 * 只有 insert 和 select —— 这张表【没有 UPDATE】是刻意的：
 * 地址快照一旦写入就是历史证据，用户事后改地址簿、甚至卖家下架技能，
 * 都不应该影响已经成交的订单地址。真需要纠正只能新增一条记录。
 *
 * 同理也不需要逻辑删除：订单被删了地址跟着不可达，留着反而便于审计。
 */
@Mapper
public interface TOrderAddressMapper {

    int insert(TOrderAddress address);

    /** 一次查出某订单的全部地址（1 条买家 + N 条卖家），Service 按 addrType 分流 */
    List<TOrderAddress> selectByOrderId(@Param("orderId") Long orderId);

    /** 批量按订单号查地址：列表页一页有多个订单时一次查回，避免 N+1 */
    List<TOrderAddress> selectByOrderNos(@Param("orderNos") List<String> orderNos);
}
