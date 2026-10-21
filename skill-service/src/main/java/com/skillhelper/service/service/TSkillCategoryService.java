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
}
