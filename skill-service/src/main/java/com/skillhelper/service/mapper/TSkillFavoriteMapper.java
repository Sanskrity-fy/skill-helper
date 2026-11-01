package com.skillhelper.service.mapper;

import com.skillhelper.service.vo.TSkillFavoriteVo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.Collection;
import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TSkillFavoriteMapper.java
 */
/**
 * 收藏 Mapper。
 *
 * 这张表没有 is_deleted，所以没有 logicDelete —— 取消收藏就是实体 DELETE。
 * 原因见 TSkillFavorite 的类注释（逻辑删除会和唯一键 uk_user_skill 打架）。
 *
 * 三个方法对应三种典型访问路径，各自都有索引兜底：
 *   - insertIgnore      → uk_user_skill        （幂等收藏）
 *   - delete            → uk_user_skill        （幂等取消）
 *   - selectFavoritedIds→ uk_user_skill 的前缀 （列表页批量查状态，走覆盖索引）
 *   - selectMyPage      → idx_user_time        （我的收藏，按时间倒序）
 */
@Mapper
public interface TSkillFavoriteMapper {

    /**
     * 幂等收藏：INSERT IGNORE。
     *
     * 返回影响行数：1 = 这次真的新增了，0 = 早就收藏过（或技能不存在）。
     * 调用方【必须】按返回值决定要不要给技能表 +1：
     * 如果不管返回值无脑 +1，用户连点 5 次收藏按钮，
     * favorite_count 就会比真实收藏数多 4 —— 这是真实项目里最常见的计数错乱来源。
     */
    int insertIgnore(@Param("userId") Long userId, @Param("skillId") Long skillId);

    /** 取消收藏。返回影响行数：1 = 真的删掉了，0 = 本来就没收藏。同理只按返回值 -1 */
    int delete(@Param("userId") Long userId, @Param("skillId") Long skillId);

    /** 单条查询：详情页判断当前用户是否已收藏 */
    Integer countByUserAndSkill(@Param("userId") Long userId, @Param("skillId") Long skillId);

    /**
     * 批量查「这些技能里哪些被我收藏了」。
     *
     * 这个方法是列表页不产生 N+1 的关键：一页 12 个技能，
     * 如果逐个调 countByUserAndSkill 就是 12 次查库。
     * 一次 IN 查询走 uk_user_skill 前缀，直接返回 id 集合。
     *
     * 调用方必须先限制集合大小（Service 里卡在 100），
     * 否则前端传一万个 id 会把 SQL 撑爆。
     */
    List<Long> selectFavoritedIds(@Param("userId") Long userId,
                                  @Param("skillIds") Collection<Long> skillIds);

    /**
     * 我的收藏分页。
     *
     * 【必须 LEFT JOIN】用 INNER JOIN 的话，技能下架/删除后收藏会凭空消失，
     * 用户会疑惑「我收藏的东西哪去了」，而且 total 与列表条数对不上。
     * 这里 LEFT JOIN 把技能当前状态一起带出，前端用 invalid 做灰显。
     */
    List<TSkillFavoriteVo> selectMyPage(@Param("userId") Long userId,
                                        @Param("offset") Long offset,
                                        @Param("pageSize") Long pageSize);

    /** 我的收藏总数：与 selectMyPage 一致地用 LEFT JOIN 计数（含失效项） */
    Long selectMyTotal(@Param("userId") Long userId);

    /** 某技能被收藏总数（对账用，正常读 t_skill_info.favorite_count 即可） */
    Long countBySkillId(@Param("skillId") Long skillId);
}
