package com.skillhelper.order.controller;

import com.skillhelper.common.result.Result;
import com.skillhelper.common.stat.OrderStatVo;
import com.skillhelper.order.mapper.StatMapper;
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
 * @fileName InternalOrderStatController.java
 */
/**
 * 内部接口：订单域日统计聚合，供 skill-user 的 XXL-JOB 统计任务拉取。
 *
 * 安全边界与其它 /internal 一致：网关只转发 /user /order /pay /service /role /permission /rag，
 * 没有 /internal 前缀的路由；各服务又只监听 127.0.0.1，外部进不来。
 * 所以这里不加 @RequiresPermission（调用方是定时任务，请求里没有用户身份）。
 *
 * 【为什么让 skill-order 算，而不是让 skill-user 直连 order_db】
 *   跨库直连会直接毁掉「一个服务一个库」的边界：
 *   一旦 skill-user 里出现了 order_db 的 SQL，order_db 改表就再也没法独立发布。
 *   统计是要长期维护的东西，它的依赖面必须收在最窄的范围内 ——
 *   所以「怎么算」留在数据所属的服务，「存到哪」交给汇总服务。
 */
@RestController
@RequestMapping("/internal/order/stat")
public class InternalOrderStatController {

    @Resource
    private StatMapper statMapper;

    /**
     * 拉取某一天的订单域统计（ALL 一行 + 每个类目一行）。
     *
     * Postman: GET http://127.0.0.1:8083/internal/order/stat/daily?statDate=2026-11-14
     *
     * @param statDate yyyy-MM-dd；格式错误直接抛异常由全局异常处理器转成业务错误，
     *                 不做「静默返回空列表」—— 统计任务拿到空列表会写入全 0，
     *                 那比报错更糟：错的数据会被当成正确结果留在库里。
     */
    @GetMapping("/daily")
    public Result<List<OrderStatVo>> daily(@RequestParam("statDate") String statDate) {
        LocalDate day;
        try {
            day = LocalDate.parse(statDate);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("statDate 必须是 yyyy-MM-dd 格式：" + statDate);
        }
        LocalDateTime begin = day.atStartOfDay();
        LocalDateTime end = begin.plusDays(1);

        List<OrderStatVo> result = new ArrayList<>();
        OrderStatVo all = statMapper.selectOrderStatAll(begin, end);
        if (all != null) {
            result.add(all);
        }
        List<OrderStatVo> byCategory = statMapper.selectOrderStatByCategory(begin, end);
        if (byCategory != null) {
            result.addAll(byCategory);
        }
        return Result.success(result);
    }
}
