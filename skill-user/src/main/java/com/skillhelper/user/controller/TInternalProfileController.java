package com.skillhelper.user.controller;

import com.skillhelper.common.profile.UserBriefVo;
import com.skillhelper.common.result.Result;
import com.skillhelper.user.service.TUserProfileService;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TInternalProfileController.java
 */
/**
 * 内部接口：给其它服务批量查用户的昵称与头像。
 *
 * 使用方：skill-service 的评价列表、咨询会话列表、服务商主页、技能详情。
 *
 * 【与 /internal/contact 的分工，不要混用】
 *   /internal/contact → 明文手机号 + 完整地址，只给「下单需要地址」的场景；
 *   /internal/profile → 昵称 + 头像 + **已脱敏**手机号，给所有"只需要知道对方是谁"的场景。
 *
 * 共用前者会让评价列表这类纯展示场景也拿到完整地址，属于不必要的数据暴露面。
 *
 * 安全边界与其它 /internal 一致：网关没有 /internal 路由，服务只监听 127.0.0.1。
 * 不加 @RequiresPermission（调用方是服务，没有用户身份）。
 */
@RestController
@RequestMapping("/internal/profile")
public class TInternalProfileController {

    @Resource
    private TUserProfileService profileService;

    /** 批量：?ids=1,2,3  —— 评价列表一页一次取回，避免 N+1 */
    @GetMapping("/batch")
    public Result<List<UserBriefVo>> listBriefs(@RequestParam("ids") List<Long> ids) {
        return Result.success(profileService.listBriefs(ids));
    }

    /** 单个（查不到返回 data=null，由调用方兜底展示） */
    @GetMapping("/{userId}")
    public Result<UserBriefVo> getBrief(@PathVariable("userId") Long userId) {
        return Result.success(profileService.getBrief(userId));
    }
}
