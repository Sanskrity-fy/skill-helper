package com.skillhelper.service.mapper;

import com.skillhelper.service.entity.TSkillInfo;
import com.skillhelper.service.vo.TSkillInfoVo;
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

    /** 分页查询：userId 必传（只能看自己的），categoryId / status / keyword 可选 */
    List<TSkillInfoVo> selectSkillPage(@Param("offset") Long offset,
                                       @Param("pageSize") Long pageSize,
                                       @Param("userId") Long userId,
                                       @Param("categoryId") Long categoryId,
                                       @Param("status") Integer status,
                                       @Param("keyword") String keyword);

    /** 分页总数：过滤条件必须与 selectSkillPage 一致 */
    Long selectSkillTotal(@Param("userId") Long userId,
                          @Param("categoryId") Long categoryId,
                          @Param("status") Integer status,
                          @Param("keyword") String keyword);

    /** 管理端审核列表：不带 user_id，能看到所有人的技能（默认筛 status=0 即待审核） */
    List<TSkillInfoVo> selectAuditPage(@Param("offset") Long offset,
                                       @Param("pageSize") Long pageSize,
                                       @Param("categoryId") Long categoryId,
                                       @Param("status") Integer status,
                                       @Param("keyword") String keyword);

    /** 审核列表总数：过滤条件必须与 selectAuditPage 一致 */
    Long selectAuditTotal(@Param("categoryId") Long categoryId,
                          @Param("status") Integer status,
                          @Param("keyword") String keyword);

    /**
     * 技能市场分页（客户视角）：只查 status = 1 上架的技能，并 LEFT JOIN 类目名。
     *
     * @param sort 排序方式：priceAsc 价格升序 / priceDesc 价格降序 / 其它值按创建时间倒序。
     *             用 choose 而非 ${} 拼接，避免 SQL 注入。
     */
    List<com.skillhelper.service.vo.TSkillMarketVo> selectMarketPage(@Param("offset") Long offset,
                                                                    @Param("pageSize") Long pageSize,
                                                                    @Param("categoryId") Long categoryId,
                                                                    @Param("keyword") String keyword,
                                                                    @Param("sort") String sort);

    /** 市场分页总数：过滤条件必须与 selectMarketPage 一致（同样只算上架技能） */
    Long selectMarketTotal(@Param("categoryId") Long categoryId,
                           @Param("keyword") String keyword);
}
