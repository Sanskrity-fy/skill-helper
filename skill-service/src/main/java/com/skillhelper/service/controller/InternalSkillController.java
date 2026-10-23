package com.skillhelper.service.controller;

import com.skillhelper.common.result.Result;
import com.skillhelper.common.skill.SkillSnapshotVo;
import com.skillhelper.service.service.TSkillInfoService;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName InternalSkillController.java
 */
/**
 * 内部接口：给 skill-order 下单时查技能快照（价格、状态、卖家）。
 *
 * 安全边界：/internal 前缀网关没有路由，服务又只监听 127.0.0.1，外部进不来。
 * 不加 @RequiresPermission：调用方是服务，请求里没有用户身份。
 *
 * 为什么不提供「按 id 批量」：下单一次通常 1~3 个技能，逐个查更简单，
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
}
