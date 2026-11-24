package com.skillhelper.common.stat;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName StatCollectResultVo.java
 */
/**
 * 一次统计采集的执行结果。
 *
 * 【为什么要有这个 VO 而不是直接返回 void】
 * 统计任务是「跨两个服务 + 一次本地写库」的组合操作，它最容易出的问题不是抛异常，
 * 而是「悄悄少采了一部分」：order-service 超时了，任务只写进去技能数，
 * 看板上订单数是 0 —— 没人报错，但数据是错的。
 * 所以这里把「哪个来源失败、为什么失败」显式返回，同时落进 t_stat_daily.fail_reason，
 * XXL-JOB 的调度日志里也能直接看到。
 *
 * 失败策略：单来源失败不中断另一个来源（能采多少采多少），
 * 但整次任务判为「部分失败」，collect_status=2，等下次调度覆盖修正。
 */
@Data
public class StatCollectResultVo {

    /** 统计日期 yyyy-MM-dd */
    private String statDate;

    /** 本次写入/更新的统计行数 */
    private Integer rowCount;

    /** 是否全部来源都采集成功 */
    private Boolean success;

    /** 采集失败的来源列表，如 ["ORDER"], ["SKILL"]；为空表示全部成功 */
    private List<String> failedSources = new ArrayList<>();

    /** 耗时（毫秒） */
    private Long costMs;
}
