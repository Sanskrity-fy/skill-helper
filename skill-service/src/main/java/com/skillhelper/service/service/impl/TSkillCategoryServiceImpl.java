package com.skillhelper.service.service.impl;

import com.skillhelper.common.exception.BizException;
import com.skillhelper.common.result.ResultCode;
import com.skillhelper.service.dto.TSkillCategoryAddDto;
import com.skillhelper.service.dto.TSkillCategoryUpdateDto;
import com.skillhelper.service.entity.TSkillCategory;
import com.skillhelper.service.mapper.TSkillCategoryMapper;
import com.skillhelper.service.service.TSkillCategoryService;
import com.skillhelper.service.vo.PageVo;
import com.skillhelper.service.vo.TSkillCategoryVo;
import jakarta.annotation.Resource;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-10-13 10:29
 * @project skill-helper
 * @fileName TSkillCategoryServiceImpl.java
 */
@Service
public class TSkillCategoryServiceImpl implements TSkillCategoryService {

    /** 根类目的 parentId 约定值，与 t_skill_category.parent_id 的默认值保持一致 */
    private static final Long ROOT_PARENT_ID = 0L;

    /** 分页缺省参数，避免前端漏传时 LIMIT 变成 NULL 直接报 SQL 错 */
    private static final Long DEFAULT_PAGE_NUM = 1L;
    private static final Long DEFAULT_PAGE_SIZE = 10L;

    /** 状态：1 启用（表默认值） */
    private static final Integer STATUS_ENABLED = 1;

    @Resource
    private TSkillCategoryMapper categoryMapper;

    @Override
    public void addCategory(TSkillCategoryAddDto dto) {
        // @NotBlank 已挡住空串，这里再兜一层：Service 也可能被内部调用（Feign/其他服务）绕过校验
        if (dto == null || dto.getCategoryName() == null || dto.getCategoryName().isBlank()) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "类目名称不能为空");
        }
        if (dto.getStatus() != null && !isValidStatus(dto.getStatus())) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "状态只能是 0(禁用) 或 1(启用)");
        }

        TSkillCategory category = new TSkillCategory();
        BeanUtils.copyProperties(dto, category);
        category.setCategoryName(dto.getCategoryName().trim());
        category.setParentId(dto.getParentId() == null ? ROOT_PARENT_ID : dto.getParentId());
        category.setSort(dto.getSort() == null ? 0 : dto.getSort());
        category.setStatus(dto.getStatus() == null ? STATUS_ENABLED : dto.getStatus());
        category.setIsDeleted(0);
        LocalDateTime now = LocalDateTime.now();
        category.setCreateTime(now);
        category.setUpdateTime(now);
        categoryMapper.insert(category);
    }

    @Override
    public void updateCategory(TSkillCategoryUpdateDto dto) {
        if (dto == null || dto.getId() == null) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "类目id不能为空");
        }
        // 父类目不能指自己：否则树结构自环，前端递归渲染会死循环
        if (dto.getParentId() != null && dto.getParentId().equals(dto.getId())) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "父类目不能是自己");
        }
        if (dto.getStatus() != null && !isValidStatus(dto.getStatus())) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "状态只能是 0(禁用) 或 1(启用)");
        }
        if (dto.getCategoryName() != null && dto.getCategoryName().isBlank()) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "类目名称不能为空");
        }

        TSkillCategory category = new TSkillCategory();
        BeanUtils.copyProperties(dto, category);
        if (dto.getCategoryName() != null) {
            category.setCategoryName(dto.getCategoryName().trim());
        }
        category.setUpdateTime(LocalDateTime.now());
        // 影响 0 行说明 id 不存在或已逻辑删除，明确告知而不是静默成功
        if (categoryMapper.update(category) == 0) {
            throw new BizException(ResultCode.NOT_FOUND.getCode(), "类目不存在或已删除");
        }
    }

    @Override
    public TSkillCategoryVo getCategoryById(Long id) {
        TSkillCategory category = categoryMapper.selectById(id);
        if (category == null) {
            throw new BizException(ResultCode.NOT_FOUND.getCode(), "类目不存在");
        }
        TSkillCategoryVo vo = new TSkillCategoryVo();
        BeanUtils.copyProperties(category, vo);
        return vo;
    }

    @Override
    public void deleteCategory(Long id) {
        // 先拦子类目：软删父节点后子节点仍在，会变成 parentId 指向「不存在的父类目」的孤儿数据，
        // 前端按 parentId 组树时这些节点会整片消失，且没有任何报错，很难排查
        Long childCount = categoryMapper.countByParentId(id);
        if (childCount != null && childCount > 0) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(),
                    "该类目下还有 " + childCount + " 个子类目，请先删除或迁移子类目");
        }
        if (categoryMapper.logicDelete(id) == 0) {
            throw new BizException(ResultCode.NOT_FOUND.getCode(), "类目不存在或已删除");
        }
    }

    @Override
    public void recoverCategory(Long id) {
        if (categoryMapper.logicRecover(id) == 0) {
            throw new BizException(ResultCode.NOT_FOUND.getCode(), "类目不存在或未被删除");
        }
    }

    @Override
    public PageVo<TSkillCategoryVo> getCategoryPage(Long pageNum, Long pageSize,
                                                    Long parentId, Integer status, String keyword) {
        long num = (pageNum == null || pageNum < 1) ? DEFAULT_PAGE_NUM : pageNum;
        long size = (pageSize == null || pageSize < 1) ? DEFAULT_PAGE_SIZE : pageSize;
        // 计算偏移量：(当前页码-1)*每页大小
        long offset = (num - 1) * size;
        // 空白关键字按「不过滤」处理，否则 LIKE '%%' 会把全表扫一遍
        String kw = (keyword == null || keyword.isBlank()) ? null : keyword.trim();

        PageVo<TSkillCategoryVo> pageVo = new PageVo<>();
        List<TSkillCategoryVo> records = categoryMapper.selectCategoryPage(offset, size, parentId, status, kw);
        pageVo.setRecords(records);
        pageVo.setTotal(categoryMapper.selectCategoryTotal(parentId, status, kw));
        pageVo.setPageNum(num);
        pageVo.setPageSize(size);
        return pageVo;
    }

    /** 状态只允许 0/1，防止前端传 2 之类的值污染字典字段 */
    private boolean isValidStatus(Integer status) {
        return status != null && (status == 0 || status == 1);
    }

    @Override
    public List<TSkillCategoryVo> listEnabledCategories() {
        return categoryMapper.selectEnabledList();
    }
}
