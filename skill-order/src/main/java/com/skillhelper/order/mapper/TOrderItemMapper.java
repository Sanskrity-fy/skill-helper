package com.skillhelper.order.mapper;

import com.skillhelper.order.entity.TOrderItem;
import com.skillhelper.order.vo.SubOrderVo;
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
/**
 * 订单明细 Mapper（= 子单的行级存储）。
 *
 * 【一单多卖家改造】这里的三个概念要分清：
 *   - 明细（一行）：一条技能
 *   - 子单（sub_order_no）：同一个卖家的若干明细
 *   - 父单（order_no）：一次支付的全部明细
 *
 * 履约状态的更新全部落在【子单】粒度上：
 * 买家确认完成时是对一个 sub_order_no 的一批明细同时生效，
 * 这样才不会出现「同一卖家的一行完成、另一行没完成」的中间态。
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

    /** 按子单号查明细（确认单个子单前要回显它包含哪些技能） */
    List<TOrderItem> selectBySubOrderNo(@Param("subOrderNo") String subOrderNo);

    /**
     * 某订单里某卖家的全部明细。
     *
     * 评价资格校验（/internal/order/{orderNo}/evaluate-check）用它：
     * 评价粒度是「子单」，而子单的主键是 (order_no, seller_user_id)，
     * 一个卖家的子单可能包含多个技能明细，所以要一次全取出来判断。
     */
    List<TOrderItem> selectByOrderNoAndSeller(@Param("orderNo") String orderNo,
                                              @Param("sellerUserId") Long sellerUserId);

    /** 批量按子单号查明细：卖家侧一页有多个子单时一次查回，避免 N+1 */
    List<TOrderItem> selectBySubOrderNos(@Param("subOrderNos") List<String> subOrderNos);

    /**
     * 卖家侧「我卖出的」列表：按子单聚合分页。
     *
     * 为什么不在 Java 里查明细再分组：那样无法分页
     * （LIMIT 会切在某条明细中间），必须让数据库先按 sub_order_no 聚合。
     *
     * 同一个子单下所有明细的 fulfill_status 一定相同（改状态是按子单整批改的），
     * 所以这里用 MAX(fulfill_status) 取值是安全的。
     */
    List<SubOrderVo> selectSellerSubOrderPage(@Param("sellerUserId") Long sellerUserId,
                                              @Param("fulfillStatus") String fulfillStatus,
                                              @Param("offset") Long offset,
                                              @Param("pageSize") Long pageSize);

    /** 卖家侧总数：按子单计数（不是按明细计数） */
    Long selectSellerSubOrderCount(@Param("sellerUserId") Long sellerUserId,
                                   @Param("fulfillStatus") String fulfillStatus);

    /**
     * 子单履约状态流转（条件更新，幂等）。
     * 影响 0 行说明状态已变（重复点击/并发），调用方据此判定而不是盲目覆盖。
     */
    int updateFulfillStatusBySubOrderNo(@Param("subOrderNo") String subOrderNo,
                                        @Param("fromStatuses") List<String> fromStatuses,
                                        @Param("toStatus") String toStatus);

    /** 整单确认：一次性推进该订单下所有处于 fromStatuses 的明细 */
    int updateFulfillStatusByOrderNo(@Param("orderNo") String orderNo,
                                     @Param("fromStatuses") List<String> fromStatuses,
                                     @Param("toStatus") String toStatus);

    /** 该订单还有几条明细没到达指定履约状态（用来判断父单能不能流转到 FINISHED） */
    Long countNotInFulfillStatus(@Param("orderNo") String orderNo,
                                 @Param("fulfillStatus") String fulfillStatus);
}
