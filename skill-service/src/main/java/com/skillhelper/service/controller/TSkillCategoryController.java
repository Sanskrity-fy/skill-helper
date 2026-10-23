package com.skillhelper.service.controller;

import com.skillhelper.common.auth.RequiresPermission;
import com.skillhelper.common.result.Result;
import com.skillhelper.service.dto.TSkillCategoryAddDto;
import com.skillhelper.service.dto.TSkillCategoryUpdateDto;
import com.skillhelper.service.service.TSkillCategoryService;
import com.skillhelper.service.vo.PageVo;
import com.skillhelper.service.vo.TSkillCategoryVo;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-10-13 10:32
 * @project skill-helper
 * @fileName TSkillCategoryController.java
 */
/**
 * 技能类目接口 —— 整类都是运营端功能（维护技能分类树）。
 *
 * 路径为什么带 /service：网关的路由是 Path=/service/** 且没有配 StripPrefix，
 * 原样转发给 skill-service，所以服务内必须以 /service 开头才能被网关命中；
 * 直接访问服务端口时也就是 127.0.0.1:8082/service/category/xxx。
 * （skill-user 的 /role 是直接访问 8081 才通，走网关不通，属于历史写法，不要照抄。）
 *
 * 鉴权：从「类级」改成了「方法级逐标」，原因只有一个 ——
 * 卖家发布技能必须能读到类目下拉数据，而类级注解会把读接口一起锁进 skill:category:manage，
 * 结果是卖家连类目都查不到、没法选类目。
 * 现在写接口（add/update/delete/recover/page）标 skill:category:manage，
 * 只读的 /list 不标注解 = 登录与否都能读，且只返回启用中的类目（不含待审核/已禁用的脏数据）。
 * 权限码见 sql/skill_category_permission.sql。
 */
@RestController
@RequestMapping("/service/category")
public class TSkillCategoryController {

    @Resource
    private TSkillCategoryService categoryService;

    /**
     * 新增类目
     */
    @PostMapping("/add")
    @RequiresPermission("skill:category:manage")
    public Result<Void> addCategory(@RequestBody @Valid TSkillCategoryAddDto dto) {
        categoryService.addCategory(dto);
        return Result.success();
    }

    /**
     * 修改类目（部分更新，只传要改的字段）
     */
    @PutMapping("/update")
    @RequiresPermission("skill:category:manage")
    public Result<Void> updateCategory(@RequestBody @Valid TSkillCategoryUpdateDto dto) {
        categoryService.updateCategory(dto);
        return Result.success();
    }

    /**
     * 根据id查询类目
     */
    @RequiresPermission("skill:category:manage")
    @GetMapping("/{id}")
    public Result<TSkillCategoryVo> getCategoryById(@PathVariable("id") Long id) {
        return Result.success(categoryService.getCategoryById(id));
    }

    /**
     * 逻辑删除类目
     */
    @DeleteMapping("/{id}")
    @RequiresPermission("skill:category:manage")
    public Result<Void> deleteCategory(@PathVariable("id") Long id) {
        categoryService.deleteCategory(id);
        return Result.success();
    }

    /**
     * 逻辑恢复类目
     *
     * 用 PUT 而不是 GET：这个接口会改数据，GET 会被浏览器预取/爬虫/误点链接触发。
     */
    @PutMapping("/recover/{id}")
    @RequiresPermission("skill:category:manage")
    public Result<Void> recoverCategory(@PathVariable("id") Long id) {
        categoryService.recoverCategory(id);
        return Result.success();
    }

    /**
     * 启用中的类目列表（发布技能时选类目用）。
     *
     * 不加 @RequiresPermission：类目是公开的字典数据，卖家/客户都要能读；
     * 只返回 status=1 且未删除的记录，不会泄露运营侧的禁用/待整理类目。
     */
    @GetMapping("/list")
    public Result<List<TSkillCategoryVo>> listEnabledCategories() {
        return Result.success(categoryService.listEnabledCategories());
    }

    /**
     * 分页查询类目列表（运营端，需要 skill:category:manage；含禁用/已删除的排查视角）。
     *
     * parentId / status / keyword 都是可选过滤条件：
     * 只传 parentId=0 即「查一级类目」，配合前端逐层展开做分类树。
     */
    @GetMapping("/page")
    @RequiresPermission("skill:category:manage")
    public Result<PageVo<TSkillCategoryVo>> getCategoryPage(
            @RequestParam("pageNum") Long pageNum,
            @RequestParam("pageSize") Long pageSize,
            @RequestParam(value = "parentId", required = false) Long parentId,
            @RequestParam(value = "status", required = false) Integer status,
            @RequestParam(value = "keyword", required = false) String keyword) {
        PageVo<TSkillCategoryVo> pageVo = categoryService.getCategoryPage(pageNum, pageSize, parentId, status, keyword);
        return Result.success(pageVo);
    }
}
