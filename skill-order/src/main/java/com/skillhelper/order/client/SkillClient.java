package com.skillhelper.order.client;

import com.skillhelper.common.result.Result;
import com.skillhelper.common.skill.SkillSnapshotVo;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName SkillClient.java
 */
/**
 * 调用 skill-service 的内部接口拿技能快照（价格、状态、卖家）。
 *
 * 为什么必须远程查而不是信前端：
 * 前端传来的 price 可以随便改，一旦信了就能 1 分钱买走 999 的服务。
 * 下单时的价格一律以 skill_db 里的当前值快照进 t_order_item。
 *
 * url 开关与其它服务一致：空 = 走 Nacos；填 http://127.0.0.1:8082 = 本地直连。
 */
@FeignClient(name = "skill-service", path = "/internal/skill", url = "${skillhelper.skill-service-url:}")
public interface SkillClient {

    @GetMapping("/{id}")
    Result<SkillSnapshotVo> getSnapshot(@PathVariable("id") Long id);
}
