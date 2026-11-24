package com.skillhelper.service.controller;

import com.skillhelper.common.result.Result;
import com.skillhelper.common.stat.SkillStatVo;
import com.skillhelper.service.mapper.StatMapper;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName InternalSkillStatController.java
 */
/**
 * 内部接口：技能域日统计聚合，供 skill-user 的 XXL-JOB 统计任务拉取。
 *
 * 安全边界与 InternalOrderStatController 一致：
 * 网关没有 /internal 前缀路由，服务只监听 127.0.0.1，外部进不来，因此不加权限注解。
 *
 * 路径注意：本服务已有 TSkillInfoController 的 @RequestMapping("/service/skill")，
 * 这里是 "/internal/skill/stat"，两者不冲突（前者走网关对外，后者只在集群内可达）。
 */
@RestController
@RequestMapping("/internal/skill/stat")
public class InternalSkillStatController {

    @Resource
    private StatMapper statMapper;

    /**
     * 拉取某一天的技能域统计（ALL 一行 + 每个类目一行）。
     *
     * Postman: GET http://127.0.0.1:8082/internal/skill/stat/daily?statDate=2026-11-14
     *
     * @param statDate yyyy-MM-dd
     */
    @GetMapping("/daily")
    public Result<List<SkillStatVo>> daily(@RequestParam("statDate") String statDate) {
        LocalDate day;
        try {
            day = LocalDate.parse(statDate);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("statDate 必须是 yyyy-MM-dd 格式：" + statDate);
        }
        LocalDateTime begin = day.atStartOfDay();
        LocalDateTime end = begin.plusDays(1);

        List<SkillStatVo> result = new ArrayList<>();
        SkillStatVo all = statMapper.selectSkillStatAll(begin, end);
        if (all != null) {
            result.add(all);
        }
        List<SkillStatVo> byCategory = statMapper.selectSkillStatByCategory(begin, end);
        if (byCategory != null) {
            result.addAll(byCategory);
        }
        return Result.success(result);
    }
}
