package com.skillhelper.service.service;

import com.skillhelper.service.dto.TSkillCategoryAddDto;
import com.skillhelper.service.dto.TSkillCategoryUpdateDto;
import com.skillhelper.service.vo.PageVo;
import com.skillhelper.service.vo.TSkillCategoryVo;

import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-10-13 10:28
 * @project skill-helper
 * @fileName TSkillCategoryService.java
 */
public interface TSkillCategoryService {

    /** 新增类目：parentId/sort/status 缺省由实现类补默认值 */
    void addCategory(TSkillCategoryAddDto dto);

    /** 修改类目（部分更新，null 字段不动） */
    void updateCategory(TSkillCategoryUpdateDto dto);

    /** 按id查询类目，查不到抛 NOT_FOUND */
    TSkillCategoryVo getCategoryById(Long id);

    /** 逻辑删除类目；存在子类目时拒绝删除 */
    void deleteCategory(Long id);

    /** 逻辑恢复类目 */
    void recoverCategory(Long id);

    /**
     * 分页查询类目。
     *
     * @param pageNum  当前页码，从 1 开始，null 或 &lt;1 按 1 处理
     * @param pageSize 每页条数，null 或 &lt;1 按 10 处理
     * @param parentId 可选：按父类目过滤
     * @param status   可选：按状态过滤（0 禁用 1 启用）
     * @param keyword  可选：类目名称模糊匹配
     */
    PageVo<TSkillCategoryVo> getCategoryPage(Long pageNum, Long pageSize,
                                             Long parentId, Integer status, String keyword);

    /** 查全部启用中的类目（发布技能时选类目用，只读、不含已禁用/已删除） */
    List<TSkillCategoryVo> listEnabledCategories();

    /**
     * 把某个类目展开成「自身 + 全部后代」的 id 列表，用于层级筛选。
     *
     * 【为什么筛选要按子树而不是精确匹配】
     *   类目是多层的（如 课业辅导类 → 代码辅导 → JAVA）。下拉里选中「课业辅导类」时，
     *   用户的心理预期是「这个大类下的全部技能」，而精确匹配只会命中
     *   恰好挂在「课业辅导类」这一层的少数技能，看起来就像筛选失效。
     *
     * @param categoryId 选中的类目 id；传 null 直接返回 null（表示不筛选）
     * @return 自身在最前的 id 列表；类目不存在时退化成只含自身的单元素列表
     */
    List<Long> listSelfAndDescendantIds(Long categoryId);

    /**
     * 「关键词命中类目名」时，返回这些类目各自整棵子树的 id 并集。
     *
     * 【为什么要这个】
     *   用户在搜索框里输入「三角洲行动」，期望的是这一类下的全部技能，
     *   而技能标题里未必出现「三角洲行动」四个字（比如它叫「跑刀老手」）。
     *   只匹配标题/描述会让这种搜索一无所获，看起来像搜索坏了。
     *
     * 匹配规则：类目名包含关键词（忽略大小写）。一个都没命中时返回 null，
     * 表示「关键词与类目无关」，SQL 里就只按标题/描述过滤。
     *
     * @param keyword 用户输入的关键词
     */
    List<Long> listIdsByNameKeywordWithDescendants(String keyword);
}
