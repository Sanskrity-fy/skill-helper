package com.skillhelper.service.client;

import com.skillhelper.common.profile.UserBriefVo;
import com.skillhelper.common.result.Result;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName UserBriefClient.java
 */
/**
 * 调 skill-user 的 /internal/profile 批量取用户昵称与头像。
 *
 * 与 UserContactClient 的分工（这一点很重要，不要混用）：
 *   - UserContactClient → 明文手机号 + 完整地址，只给「下单需要地址」的场景用；
 *   - UserBriefClient   → 昵称 + 头像 + 已脱敏手机号，给评价列表、咨询会话、
 *                         服务商主页这些「只需要知道对方是谁」的场景用。
 *
 * 共用同一个 Feign 客户端会强迫所有展示场景都拿到完整地址，
 * 属于不必要的数据暴露面。
 *
 * contextId 必须显式写：本类与 UserContactClient / UserAuthClient
 * 同指向 skill-user，Feign 默认拿服务名当上下文 id，会重复注册导致启动失败。
 */
@FeignClient(name = "skill-user", contextId = "userBriefClient",
        path = "/internal/profile", url = "${skillhelper.user-service-url:}")
public interface UserBriefClient {

    /** 批量：?ids=1,2,3 */
    @GetMapping("/batch")
    Result<List<UserBriefVo>> listBriefs(@RequestParam("ids") List<Long> ids);
}
