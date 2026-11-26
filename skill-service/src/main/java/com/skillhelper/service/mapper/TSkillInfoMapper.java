package com.skillhelper.service.mapper;

import com.skillhelper.service.entity.TSkillInfo;
import com.skillhelper.service.vo.TSkillDetailVo;
import com.skillhelper.service.vo.TSkillInfoVo;
import com.skillhelper.service.vo.TSkillMarketVo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-10-21 10:08
 * @project skill-helper
 * @fileName TSkillInfoMapper.java
 */
/**
 * 技能信息 Mapper。
 *
 * 注意 WHERE 条件里的 user_id：更新/删除/恢复的 SQL 都带 user_id = #{userId}，
 * 也就是把「只能改自己的数据」下沉到 SQL 层。
 * Service 里已经查过一次归属并给出明确报错，这里再带一遍是防御性冗余：
 * 万一将来有人绕过 Service 直接调 Mapper，也不会误改别人的技能。
 *
 * 例外是审核相关的两个方法（updateStatusById / selectAuditPage）：
 * 它们属于管理端动作，本来就要跨用户操作，所以不带 user_id 条件 ——
 * 但权限码 skill:audit 只在 Controller 上开放，卖家调不到。
 *
 * 【optimize_v2 新增】三组方法：
 *   - 冗余计数维护：incrFavoriteCount / recomputeRating / incrSalesCount
 *   - 审核落痕迹：updateAudit（同时写 reject_reason / audit_time / audit_user_id）
 *   - 客户详情：selectDetailById / countOnSaleBySeller / selectOnSalePageBySeller
 */
@Mapper
public interface TSkillInfoMapper {

    int insert(TSkillInfo skillInfo);

    /** 部分更新，条件带 user_id + is_deleted，影响 0 行即视为「不是你的 / 不存在 / 已删除」 */
    int update(TSkillInfo skillInfo);

    TSkillInfo selectById(@Param("id") Long id);

    int logicDelete(@Param("id") Long id, @Param("userId") Long userId);

    int logicRecover(@Param("id") Long id, @Param("userId") Long userId);

    /** 管理端审核：只改状态，不带 user_id（要能审别人的技能），但仍限定未删除 */
    int updateStatusById(@Param("id") Long id, @Param("status") Integer status);

    /* ==================== 分页（卖家 / 管理端） ==================== */

    /** 分页查询：userId 必传（只能看自己的），categoryId / status / keyword 可选 */
    List<TSkillInfoVo> selectSkillPage(@Param("offset") Long offset,
                                       @Param("pageSize") Long pageSize,
                                       @Param("userId") Long userId,
                                       @Param("categoryIds") List<Long> categoryIds,
                                       @Param("status") Integer status,
                                       @Param("keyword") String keyword,
                                       @Param("keywordCategoryIds") List<Long> keywordCategoryIds);

    /** 分页总数：过滤条件必须与 selectSkillPage 一致 */
    Long selectSkillTotal(@Param("userId") Long userId,
                          @Param("categoryIds") List<Long> categoryIds,
                          @Param("status") Integer status,
                          @Param("keyword") String keyword,
                                       @Param("keywordCategoryIds") List<Long> keywordCategoryIds);

    /** 管理端审核列表：不带 user_id，能看到所有人的技能（默认筛 status=0 即待审核） */
    List<TSkillInfoVo> selectAuditPage(@Param("offset") Long offset,
                                       @Param("pageSize") Long pageSize,
                                       @Param("categoryIds") List<Long> categoryIds,
                                       @Param("status") Integer status,
                                       @Param("keyword") String keyword,
                                       @Param("keywordCategoryIds") List<Long> keywordCategoryIds);

    /** 审核列表总数：过滤条件必须与 selectAuditPage 一致 */
    Long selectAuditTotal(@Param("categoryIds") List<Long> categoryIds,
                          @Param("status") Integer status,
                          @Param("keyword") String keyword,
                                       @Param("keywordCategoryIds") List<Long> keywordCategoryIds);

    /* ==================== 技能市场（客户视角） ==================== */

    /**
     * 技能市场分页。
     *
     * 三处容易踩的坑，都在 XML 里处理了：
     * 1. 只查 status = 1，且【类目必须启用】—— 需求要求「禁用类目已有技能保留但停止展示」，
     *    原来只过滤了技能状态，禁用一个类目后它的技能照样挂在市场上。
     * 2. 类目名用 LEFT JOIN：不能用 INNER JOIN，否则类目被删的技能会整片消失。
     * 3. 排序用 choose 生成，绝不 ${} 拼 SQL。支持的取值：
     *    priceAsc / priceDesc / salesDesc / ratingDesc / 其它（默认按创建时间倒序）。
     *
     * @param keyword 关键词：同时匹配标题与服务描述（原实现只搜标题，与需求不符）
     */
    List<TSkillMarketVo> selectMarketPage(@Param("offset") Long offset,
                                          @Param("pageSize") Long pageSize,
                                          @Param("categoryIds") List<Long> categoryIds,
                                          @Param("keyword") String keyword,
                                          @Param("keywordCategoryIds") List<Long> keywordCategoryIds,
                                          @Param("sort") String sort);

    /** 市场分页总数：过滤条件必须与 selectMarketPage 完全一致，否则会出现「有数据但总数 0」 */
    Long selectMarketTotal(@Param("categoryIds") List<Long> categoryIds,
                           @Param("keyword") String keyword,
                                       @Param("keywordCategoryIds") List<Long> keywordCategoryIds);

    /** 市场卡片需要的卖家联系方式字段不在这里返回（在 user_db），由 Service 批量 Feign 补齐 */

    /* ==================== 客户详情 ==================== */

    /**
     * 技能详情（客户视角）。
     *
     * 注意 WHERE 里同样带 status = 1 + 类目启用：
     * 详情页是「直接敲 URL 也能访问」的入口，只在列表过滤是不够的 ——
     * 否则禁用类目/已下架的技能仍然能通过 id 被打开。
     * 查不到时 Service 统一报「技能不存在或已下架」，不暴露具体原因。
     */
    TSkillDetailVo selectDetailById(@Param("id") Long id);

    /** 服务商在售技能数（详情页「TA 的全部技能」入口） */
    Long countOnSaleBySeller(@Param("userId") Long userId);

    /**
     * 某服务商的全部在售技能（进入服务商主页查看其全部技能）。
     * 只返回上架技能且类目启用，与市场口径保持一致。
     */
    List<TSkillMarketVo> selectOnSalePageBySeller(@Param("userId") Long userId,
                                                  @Param("offset") Long offset,
                                                  @Param("pageSize") Long pageSize);

    /** 服务商在售技能总数，与 selectOnSalePageBySeller 口径一致 */
    Long countOnSalePageBySeller(@Param("userId") Long userId);

    /* ==================== 冗余计数维护 ==================== */

    /**
     * 收藏数增减（delta 可正可负）。
     *
     * 用 `GREATEST(favorite_count + #{delta}, 0)` 兜住负数：
     * 万一出现并发导致的重复扣减，计数最差也只是变成 0，不会出现 -1 这种脏值。
     * 调用方必须只在「INSERT 真的插入了 / DELETE 真的删掉了」时才调用它，
     * 否则前端连点会把计数刷爆（详见 TSkillFavoriteServiceImpl）。
     */
    int incrFavoriteCount(@Param("id") Long id, @Param("delta") Integer delta);

    /** 成交笔数增减：子单流转到 FINISHED 时 +num */
    int incrSalesCount(@Param("id") Long id, @Param("delta") Integer delta);

    /**
     * 重算评分（评价提交/屏蔽/撤销屏蔽后调用）。
     *
     * 【为什么用重算而不是增量公式】
     * 增量写法 `rating_avg = (rating_avg*rating_count + ?)/(rating_count+1)` 在并发下会漂移：
     * 两个事务同时读到旧的 rating_count，各自算一次，后写的覆盖先写的，评分就永久偏了。
     * 重算是一条 SQL 直接从明细算，天然幂等，重复执行结果一致。
     *
     * 代价是每次评价多一次聚合查询；单技能评价量在万级以下时，
     * idx_skill_show (skill_id, status, create_time) 完全可以承受。
     */
    int recomputeRating(@Param("id") Long id);

    /* ==================== 审核痕迹 ==================== */

    /**
     * 审核落库：状态 + 驳回理由 + 审核时间 + 审核人，一次写完。
     *
     * 通过（status=1）时把 reject_reason 清空 —— 否则会出现
     * 「已上架但还挂着上次驳回理由」这种自相矛盾的数据。
     */
    int updateAudit(@Param("id") Long id,
                    @Param("status") Integer status,
                    @Param("rejectReason") String rejectReason,
                    @Param("auditUserId") Long auditUserId);
}
