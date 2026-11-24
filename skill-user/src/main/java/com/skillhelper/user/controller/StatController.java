package com.skillhelper.user.controller;

import com.skillhelper.common.auth.RequiresPermission;
import com.skillhelper.common.exception.BizException;
import com.skillhelper.common.result.Result;
import com.skillhelper.common.result.ResultCode;
import com.skillhelper.user.service.StatDailyService;
import com.skillhelper.user.vo.StatOverviewVo;
import com.skillhelper.user.vo.StatTrendVo;
import com.skillhelper.common.stat.StatCollectResultVo;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName StatController.java
 */
/**
 * 运营数据看板接口。
 *
 * 【路径为什么是 /user/stat 而不是 /stat】
 *   网关只转发 /user /role /permission /service /order /pay /rag 这几个前缀，
 *   新增一个 /stat 前缀就必须同时改网关路由 + CORS + 鉴权白名单，牵一发动全身。
 *   而 /user/** 已经配好，站内消息（/user/message）也是这么挂的。
 *   统计的落库方就是 skill-user，挂在 /user 下面语义上也自洽。
 *   （项目里 /role/** 走网关不通属于历史遗留写法，不要照抄那个模式。）
 *
 * 权限：
 *   stat:view   看板查询 —— 给运营看数，只读；
 *   stat:manage 手动重算 —— 会触发跨服务采集与大批量 upsert，比只读危险得多。
 *   两者分开授权，避免「给某人看板权限」变成「顺手能把统计数据刷掉」。
 */
@RestController
@RequestMapping("/user/stat")
public class StatController {

    @Resource
    private StatDailyService statDailyService;

    /**
     * 看板大数字。
     *
     * Postman: GET http://localhost:8080/user/stat/overview
     */
    @GetMapping("/overview")
    @RequiresPermission("stat:view")
    public Result<StatOverviewVo> overview() {
        return Result.success(statDailyService.overview());
    }

    /**
     * 趋势数据（折线图 / 柱状图）。
     *
     * Postman: GET http://localhost:8080/user/stat/trend
     *              ?source=ORDER&dimType=ALL&begin=2026-11-01&end=2026-11-14
     *
     * @param source  USER / ORDER / SKILL
     * @param dimType ALL（默认）或 CATEGORY
     * @param dimId   查具体类目时传 category_id；ALL 维度不用传
     */
    @GetMapping("/trend")
    @RequiresPermission("stat:view")
    public Result<List<StatTrendVo>> trend(@RequestParam("source") String source,
                                           @RequestParam(value = "dimType", defaultValue = "ALL") String dimType,
                                           @RequestParam(value = "dimId", required = false) Long dimId,
                                           @RequestParam("begin") String begin,
                                           @RequestParam("end") String end) {
        return Result.success(statDailyService.trend(source, dimType, dimId,
                parseDate(begin, "begin"), parseDate(end, "end")));
    }

    /**
     * 手动触发统计采集（补数 / 修数 / 演示时立刻出数）。
     *
     * Postman: POST http://localhost:8080/user/stat/collect?begin=2026-11-01&end=2026-11-14
     *
     * 这是 XXL-JOB 之外的第二条触发路径，用途有两个：
     *   1) 调度中心还没部署时，也能把统计跑起来（答辩现场兜底）；
     *   2) 发现某几天数据错了，可以立刻重跑，不用等下一次 cron。
     *
     * begin/end 都不传时默认统计昨天 —— 与 StatDailyJob 的默认参数保持一致，
     * 避免「网页点一下」和「定时跑一次」得到不同结果。
     */
    @PostMapping("/collect")
    @RequiresPermission("stat:manage")
    public Result<List<StatCollectResultVo>> collect(
            @RequestParam(value = "begin", required = false) String begin,
            @RequestParam(value = "end", required = false) String end) {

        LocalDate day = LocalDate.now().minusDays(1);
        LocalDate beginDay = begin == null || begin.isBlank() ? day : parseDate(begin, "begin");
        LocalDate endDay = end == null || end.isBlank() ? beginDay : parseDate(end, "end");
        return Result.success(statDailyService.collectRange(beginDay, endDay));
    }

    private LocalDate parseDate(String text, String field) {
        try {
            return LocalDate.parse(text.trim());
        } catch (DateTimeParseException | NullPointerException e) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(),
                    field + " 必须是 yyyy-MM-dd 格式：" + text);
        }
    }
}
