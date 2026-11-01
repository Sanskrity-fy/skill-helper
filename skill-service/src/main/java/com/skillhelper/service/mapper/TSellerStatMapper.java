package com.skillhelper.service.mapper;

import com.skillhelper.service.entity.TSellerStat;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TSellerStatMapper.java
 */
/**
 * 服务商统计 Mapper（t_seller_stat，主键就是 seller_user_id）。
 *
 * 【为什么评分放 skill_db 而不是 user_db】
 * 评价数据在 skill_db。如果评分写 user_db，每次评价都要
 * 「本库写评价 + Feign 调 user_db 更新评分」—— 这是一个分布式事务，
 * 本地 @Transactional 管不住，RPC 一失败就永久不一致。
 * 放同一个库，两个写操作在同一个本地事务里，天然强一致。
 *
 * 【为什么用 recompute 而不是增量】
 * 与 TSkillInfoMapper.recomputeRating 同一个理由：增量公式在并发下会漂移。
 * 重算是一次聚合查询，幂等，重复执行结果一致，也方便定时任务全量校准。
 */
@Mapper
public interface TSellerStatMapper {

    /** 首次初始化（服务商第一次被评价 / 第一次有订单时插入） */
    int insertIfAbsent(@Param("sellerUserId") Long sellerUserId);

    TSellerStat selectById(@Param("sellerUserId") Long sellerUserId);

    /**
     * 重算评分：只统计 status=1 的展示中评价。
     *
     * 被屏蔽的评价不能再给服务商贡献分数 —— 否则「屏蔽了但评分没变」，
     * 用户看到的分数和实际评价对不上。
     * 同时这个语句在统计行不存在时会更新 0 行，所以调用前必须先 insertIfAbsent。
     */
    int recomputeRating(@Param("sellerUserId") Long sellerUserId);

    /**
     * 重算完成率：finish_count / order_count。
     *
     * 需求②要求「收益统计…按日、月、全部三个维度统计订单收益、成交笔数与完成率」。
     * 订单数据在 order_db，这里没法直接 JOIN，所以这两个数由
     * skill-order 通过内部接口回写（见 InternalSkillController 的 stats 端点）。
     * 本方法只负责把已有的两个计数换算成百分比，避免前端每次都做除法。
     */
    int recomputeFinishRate(@Param("sellerUserId") Long sellerUserId);

    /** 订单侧回写：累计订单数 / 完成数 / 收益（order 服务完成子单时调） */
    int incrOrderStat(@Param("sellerUserId") Long sellerUserId,
                      @Param("orderDelta") Integer orderDelta,
                      @Param("finishDelta") Integer finishDelta,
                      @Param("incomeDelta") java.math.BigDecimal incomeDelta);

    /** 批量查（市场列表/详情页要展示服务商评分，一次 IN 查完，避免 N+1） */
    java.util.List<TSellerStat> selectByIds(@Param("ids") java.util.Collection<Long> ids);
}
