package com.skillhelper.service.controller;

import com.skillhelper.common.result.Result;
import com.skillhelper.service.service.TSkillFavoriteService;
import com.skillhelper.service.vo.PageVo;
import com.skillhelper.service.vo.TSkillFavoriteVo;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Set;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TSkillFavoriteController.java
 */
/**
 * 技能收藏接口（客户视角）。
 *
 * 为什么不加 @RequiresPermission：客户角色本身没有额外权限码（与技能市场一致）。
 * 登录校验在 Service 里用 UserContext 完成 —— 拿不到身份直接抛 1006。
 *
 * 路径带 /service 前缀：网关路由 Path=/service/** 且未配 StripPrefix，原样转发。
 *
 * 【收藏 / 取消收藏都是幂等接口，所以都用 POST/DELETE 而不做 toggle】
 * toggle 语义在并发下很危险：网络重试会把「收藏」变成「取消」。
 * 分成两个明确的接口，重发多少次结果都一样，这是幂等接口的标准做法。
 */
@RestController
@RequestMapping("/service/favorite")
public class TSkillFavoriteController {

    @Resource
    private TSkillFavoriteService favoriteService;

    /**
     * 收藏技能（幂等）。
     *
     * Postman: POST /service/favorite/12
     * 重复调用不会报错，技能表的 favorite_count 也不会被重复累加。
     */
    @PostMapping("/{skillId}")
    public Result<Boolean> add(@PathVariable("skillId") Long skillId) {
        favoriteService.add(skillId);
        return Result.success(true);
    }

    /**
     * 取消收藏（幂等）。
     *
     * Postman: DELETE /service/favorite/12
     */
    @DeleteMapping("/{skillId}")
    public Result<Boolean> remove(@PathVariable("skillId") Long skillId) {
        favoriteService.remove(skillId);
        return Result.success(true);
    }

    /**
     * 查询单个技能是否已收藏（详情页用）。
     */
    @GetMapping("/status/{skillId}")
    public Result<Boolean> status(@PathVariable("skillId") Long skillId) {
        return Result.success(favoriteService.isFavorited(skillId));
    }

    /**
     * 批量查询收藏状态（列表页用，避免 N+1）。
     *
     * Postman: GET /service/favorite/batch-status?skillIds=1,2,3
     * 返回的是「已收藏的那些 id 集合」，前端拿它和当前页数据求交集即可。
     *
     * 为什么返回集合而不是 Map<Long, Boolean>：
     * 一页 12 条里通常只有 0~2 条被收藏，返回集合的响应体小得多，
     * 前端 `ids.includes(row.id)` 一行就够。
     *
     * 路径刻意写成 /batch-status 而不是 /status/batch：
     * 后者会和 /status/{skillId} 撞在同一个前缀上，
     * 虽然 Spring 的路径匹配会优先选字面量、能正常路由，
     * 但一旦哪天有人给 {skillId} 加上正则约束，两条路由就会开始互相干扰。
     * 换成一个平级的独立路径，永远不会有这个歧义。
     */
    @GetMapping("/batch-status")
    public Result<Set<Long>> batchStatus(@RequestParam("skillIds") List<Long> skillIds) {
        return Result.success(favoriteService.favoritedIds(skillIds));
    }

    /**
     * 我的收藏分页。
     *
     * 失效的收藏（技能下架/删除）不会消失，而是带 invalid=true + invalidReason 返回，
     * 前端灰显并给出原因，用户可以自己决定要不要删掉它。
     */
    @GetMapping("/page")
    public Result<PageVo<TSkillFavoriteVo>> page(
            @RequestParam(value = "pageNum", required = false) Long pageNum,
            @RequestParam(value = "pageSize", required = false) Long pageSize) {
        return Result.success(favoriteService.myPage(pageNum, pageSize));
    }
}
