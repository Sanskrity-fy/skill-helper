package com.skillhelper.order.mapper;

import com.skillhelper.order.entity.TOrder;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TOrderMapper.java
 */
/**
 * 订单主表 Mapper。
 *
 * 全部手写 XML（不用 BaseMapper）的原因与其它模块一致：
 * t_order 没有 @TableLogic，is_deleted 必须自己过滤；
 * 而且状态流转需要「带前置状态的条件更新」，这用 Wrapper 写反而更难读。
 */
@Mapper
public interface TOrderMapper {

    int insert(TOrder order);

    /** 按订单号查（不过滤买家），内部接口与权限校验前用 */
    TOrder selectByOrderNo(@Param("orderNo") String orderNo);

    /** 按订单号 + 买家查：普通买家操作前必须先过这一关，越权直接查不到 */
    TOrder selectByOrderNoAndBuyer(@Param("orderNo") String orderNo,
                                   @Param("buyerUserId") Long buyerUserId);

    /** 我的订单分页（买家视角），status 可空 */
    List<TOrder> selectPageByBuyer(@Param("buyerUserId") Long buyerUserId,
                                   @Param("status") Integer status,
                                   @Param("offset") Long offset,
                                   @Param("pageSize") Long pageSize);

    Long selectCountByBuyer(@Param("buyerUserId") Long buyerUserId,
                            @Param("status") Integer status);

    /**
     * 状态流转（幂等的关键）：改成「已支付」并写支付时间。
     *
     * 只有当前状态在 fromStatuses 里才会更新，返回 0 行就代表「状态已经变了」——
     * 支付宝异步通知会重复投递，消费端靠这个条件更新天然去重，不需要分布式锁。
     */
    int updateToPaid(@Param("orderNo") String orderNo,
                     @Param("fromStatuses") List<Integer> fromStatuses,
                     @Param("payTime") LocalDateTime payTime);

    /** 状态流转：改成「交易完成」并写完成时间 */
    int updateToFinished(@Param("orderNo") String orderNo,
                         @Param("fromStatuses") List<Integer> fromStatuses,
                         @Param("finishTime") LocalDateTime finishTime);

    /** 纯状态流转（支付中 / 支付失败），不碰时间列 */
    int updateStatus(@Param("orderNo") String orderNo,
                     @Param("fromStatuses") List<Integer> fromStatuses,
                     @Param("toStatus") Integer toStatus);
}
