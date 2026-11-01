package com.skillhelper.service.mapper;

import com.skillhelper.service.entity.TSkillComment;
import com.skillhelper.service.vo.TSkillCommentVo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TSkillCommentMapper.java
 */
/**
 * 评价 Mapper。
 *
 * 【幂等的实现位置】
 * 不在这个接口里做「先查再插」，而是直接 insert 然后让 uk_order_seller 报错，
 * Service 捕获 DuplicateKeyException 转成友好提示。
 * 原因：查与插之间永远有窗口，两个并发请求会同时查到「没评过」然后双双插入，
 * 唯一索引是唯一能兜住并发的手段。
 *
 * 【屏蔽与删除的分工】
 * hide 开头的两个方法只改 status，永远不碰 is_deleted —— 原始记录必须保留。
 * 整张表也没有提供物理删除的方法。
 */
@Mapper
public interface TSkillCommentMapper {

    /** 提交评价：靠 uk_order_seller 兜重复提交，Service 里捕获 DuplicateKeyException */
    int insert(TSkillComment comment);

    TSkillComment selectById(@Param("id") Long id);

    /** 某订单里某服务商是否已评价（用于提交前给友好提示，真正的幂等靠唯一索引） */
    TSkillComment selectByOrderAndSeller(@Param("orderId") Long orderId,
                                         @Param("sellerUserId") Long sellerUserId);

    /* ==================== 用户侧列表（只看 status=1） ==================== */

    /**
     * 技能详情页的评价列表。
     *
     * 只返回 status = 1（正常展示）：被屏蔽的评价不能出现在用户视野里。
     * ORDER BY create_time DESC 走 idx_skill_show (skill_id, status, create_time)。
     */
    List<TSkillCommentVo> selectSkillCommentPage(@Param("skillId") Long skillId,
                                                 @Param("score") Integer score,
                                                 @Param("offset") Long offset,
                                                 @Param("pageSize") Long pageSize);

    Long selectSkillCommentTotal(@Param("skillId") Long skillId,
                                 @Param("score") Integer score);

    /** 服务商主页的评价列表（"TA 收到的评价"） */
    List<TSkillCommentVo> selectSellerCommentPage(@Param("sellerUserId") Long sellerUserId,
                                                  @Param("offset") Long offset,
                                                  @Param("pageSize") Long pageSize);

    Long selectSellerCommentTotal(@Param("sellerUserId") Long sellerUserId);

    /** 评价人自己的评价（"我的评价"，含被屏蔽的，让用户知道为什么不见了） */
    List<TSkillCommentVo> selectMyCommentPage(@Param("fromUserId") Long fromUserId,
                                              @Param("offset") Long offset,
                                              @Param("pageSize") Long pageSize);

    Long selectMyCommentTotal(@Param("fromUserId") Long fromUserId);

    /* ==================== 评分分布 ==================== */

    /**
     * 星级分布：返回 score -> count。
     *
     * 用一次 GROUP BY 而不是往 t_skill_info 上再冗余 5 个星级的列：
     * 星级分布只用于详情页展示、不参与排序，为它加 5 列是纯写放大。
     * 一次 GROUP BY 走 idx_skill_show，单技能评价在万级以下完全够用。
     */
    List<java.util.Map<String, Object>> selectScoreDistribution(@Param("skillId") Long skillId);

    /* ==================== 管理端 ==================== */

    /**
     * 管理端评价列表：能看到所有状态，包括被屏蔽的原文。
     *
     * 这是「删除须填写理由并保留原始记录」的落地点 ——
     * 屏蔽后用户侧看不到，但管理员在这里仍然能翻出原文和屏蔽理由。
     */
    List<TSkillCommentVo> selectAdminPage(@Param("status") Integer status,
                                          @Param("skillId") Long skillId,
                                          @Param("sellerUserId") Long sellerUserId,
                                          @Param("orderNo") String orderNo,
                                          @Param("keyword") String keyword,
                                          @Param("offset") Long offset,
                                          @Param("pageSize") Long pageSize);

    Long selectAdminTotal(@Param("status") Integer status,
                          @Param("skillId") Long skillId,
                          @Param("sellerUserId") Long sellerUserId,
                          @Param("orderNo") String orderNo,
                          @Param("keyword") String keyword);

    /* ==================== 状态变更 ==================== */

    /**
     * 屏蔽评价。
     *
     * 条件带 status = 1：重复屏蔽影响 0 行，调用方据此判重（幂等）。
     * 注意只改 status，不动 is_deleted —— 这就是「保留原始记录」。
     */
    int hide(@Param("id") Long id,
             @Param("hideReason") String hideReason,
             @Param("hideBy") Long hideBy);

    /** 撤销屏蔽：status 从 2 回到 1，同时清空屏蔽痕迹 */
    int unhide(@Param("id") Long id);

    /** 服务商回复：只允许回复一次，条件带 reply_content IS NULL 保证幂等 */
    int reply(@Param("id") Long id,
              @Param("replyContent") String replyContent);

    /** 服务商评价统计（t_seller_stat 失效或首次初始化时用一次全量重算） */
    List<java.util.Map<String, Object>> selectSellerStatGroup();
}
