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
 */
@Mapper
public interface TSkillInfoMapper {

    int insert(TSkillInfo skillInfo);

    /** 部分更新，条件带 user_id + is_deleted，影响 0 行即视为「不是你的 / 不存在 / 已删除」 */
    int update(TSkillInfo skillInfo);

    TSkillInfo selectById(@Param("id") Long id);

    int logicDelete(@Param("id") Long id, @Param("userId") Long userId);

    int logicRecover(@Param("id") Long id, @Param("userId") Long userId);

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
}
