package com.skillhelper.service.controller;

import com.skillhelper.common.result.Result;
import com.skillhelper.common.skill.SkillSnapshotVo;
import com.skillhelper.service.service.TSkillInfoService;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName InternalSkillController.java
 */
/**
 * 内部接口：给其它微服务调用。
 *
 * 安全边界：/internal 前缀网关没有路由（只转发 /user /role /permission /service
 * /order /pay /rag），服务又只监听 127.0.0.1，外部进不来。
 * 不加 @RequiresPermission：调用方是服务，请求里没有用户身份，加了会被判成 1006。
 *
 * 为什么不提供「按 id 批量」的快照查询：下单一次通常 1~3 个技能，逐个查更简单，
 * 而且每个技能都要单独校验状态，批量反而要再写一遍分组逻辑。
 */
@RestController
@RequestMapping("/internal/skill")
public class InternalSkillController {

    @Resource
    private TSkillInfoService skillInfoService;

    /** 技能快照：不存在或已删除时返回 404 业务码 */
    @GetMapping("/{id}")
    public Result<SkillSnapshotVo> getSnapshot(@PathVariable("id") Long id) {
        return Result.success(skillInfoService.getSkillSnapshot(id));
    }

    /**
     * 成交笔数回写：skill-order 在子单流转到 FINISHED（买家确认收货）时调用。
     *
     * Postman: POST /internal/skill/12/sales?delta=2
     *
     * 【为什么必须走内部 HTTP 接口，而不是 order 直接 UPDATE】
     * 成交笔数落在 t_skill_info（skill_db），而订单在 order_db。
     * order_db 的连接写不到 skill_db —— 跨库写是禁止的。
     * 只能由 skill-service 提供能力，order 侧调用。
     *
     * delta 可以为负（退款场景），SQL 里用 GREATEST(..., 0) 兜住负数，
     * 最差也只是归零，不会出现 sales_count = -1 这种一眼就知道坏了的脏值。
     *
     * 幂等由调用方保证：order 侧只在「子单状态真的从非 FINISHED 变成 FINISHED」
     * 时才调用一次（那边的条件 UPDATE 影响行数就是判据）。
     */
    @PostMapping("/{id}/sales")
    public Result<Void> addSales(@PathVariable("id") Long id,
                                 @RequestParam("delta") Integer delta) {
        skillInfoService.addSalesCount(id, delta);
        return Result.success();
    }
}
