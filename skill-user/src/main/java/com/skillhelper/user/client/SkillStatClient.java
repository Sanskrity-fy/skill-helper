package com.skillhelper.user.client;

import com.skillhelper.common.result.Result;
import com.skillhelper.common.stat.SkillStatVo;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName SkillStatClient.java
 */
/**
 * 调用 skill-service 的内部统计接口，拉取技能域聚合值。
 *
 * contextId 与 OrderStatClient 同理：指向不同服务也要显式区分，
 * 将来若再有指向 skill-service 的客户端，靠 contextId 区分而不是靠类名。
 *
 * url 开关与其它服务一致：空 = 走 Nacos；填 http://127.0.0.1:8082 = 本地直连。
 */
@FeignClient(name = "skill-service", contextId = "statSkillStatClient",
        path = "/internal/skill/stat", url = "${skillhelper.skill-service-url:}")
public interface SkillStatClient {

    /**
     * 某一天的技能域统计：列表首行是 ALL，其余每行一个类目。
     *
     * @param statDate yyyy-MM-dd
     */
    @GetMapping("/daily")
    Result<List<SkillStatVo>> daily(@RequestParam("statDate") String statDate);
}
