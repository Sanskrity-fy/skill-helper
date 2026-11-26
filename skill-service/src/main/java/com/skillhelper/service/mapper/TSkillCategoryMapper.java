package com.skillhelper.service.mapper;

import com.skillhelper.service.entity.TSkillCategory;
import com.skillhelper.service.vo.TSkillCategoryVo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-10-13 10:25
 * @project skill-helper
 * @fileName TSkillCategoryMapper.java
 */
/**
 * 技能类目 Mapper。
 *
 * 全部语句都手写在 resources/com/skillhelper/service/mapper/TSkillCategoryMapper.xml，
 * 不用 mybatis-plus 的 BaseMapper：一是本项目所有逻辑删除都是手写
 * （实体没有 @TableLogic，软删必须显式写 is_deleted = 0），二是与角色模块保持同一套写法。
 */
@Mapper
public interface TSkillCategoryMapper {

    int insert(TSkillCategory category);

    /** 部分更新：只更新非 null 字段（XML 里用 <set> + <if> 实现） */
    int update(TSkillCategory category);

    TSkillCategory selectById(@Param("id") Long id);

    int logicDelete(@Param("id") Long id);

    int logicRecover(@Param("id") Long id);

    /** 分页查询：parentId / status / keyword 均为可选过滤条件 */
    List<TSkillCategoryVo> selectCategoryPage(@Param("offset") Long offset,
                                              @Param("pageSize") Long pageSize,
                                              @Param("parentId") Long parentId,
                                              @Param("status") Integer status,
                                              @Param("keyword") String keyword);

    /** 分页总数：过滤条件必须与 selectCategoryPage 完全一致，否则翻页条数对不上 */
    Long selectCategoryTotal(@Param("parentId") Long parentId,
                             @Param("status") Integer status,
                             @Param("keyword") String keyword);

    /** 查某类目下未删除的子类目数量（删除前拦截，避免产生孤儿节点） */
    Long countByParentId(@Param("parentId") Long parentId);

    /** 查全部启用中的类目（卖家发布技能时选类目用，按 sort 升序） */
    List<TSkillCategoryVo> selectEnabledList();

    /**
     * 查全部「未删除」类目（不筛 status）。
     *
     * 只用于在服务端把某个类目展开成「自身 + 全部后代」的 id 列表：
     * 即使是禁用类目，它下面也可能挂着历史技能，筛选时不能把它从树里剪掉，
     * 否则「选父类目」会漏掉后代里的技能。
     */
    List<TSkillCategoryVo> selectAllNotDeleted();
}
