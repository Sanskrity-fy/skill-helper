package com.skillhelper.user.job;

import com.skillhelper.common.stat.StatCollectResultVo;
import com.skillhelper.user.service.StatDailyService;
import com.xxl.job.core.context.XxlJobHelper;
import com.xxl.job.core.handler.annotation.XxlJob;
import jakarta.annotation.Resource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName StatDailyJob.java
 */
/**
 * 日统计采集任务（XXL-JOB BEAN 模式）。
 *
 * 【BEAN 模式 vs GLUE 模式】
 *   用 BEAN：任务逻辑跟着代码走版本管理，改了逻辑要重新发版 ——
 *   这对「统计口径」这种必须可追溯的东西是优点，而不是缺点。
 *   GLUE 那种「在调度中心网页上改代码」的模式，改完谁也说不清线上跑的是哪版，
 *   统计口径一旦不可追溯，看板数字就没法拿来写进论文。
 *
 * 【运行参数（调度中心「任务参数」栏）支持三种写法】
 *   1) 留空 / yesterday  -> 统计昨天（默认；凌晨跑一天结算一次）
 *   2) today             -> 统计今天（半天数据，演示时想立刻看到数字用这个）
 *   3) 2026-11-14        -> 统计指定某一天
 *   4) 2026-11-01~2026-11-14 -> 补一段区间（最多 92 天，见 StatDailyServiceImpl）
 *
 * 【为什么返回 handleFail 而不是吞掉异常】
 *   XXL-JOB 的失败判定看的是 handleSuccess/handleFail。
 *   全吞掉会让调度中心的「失败告警 + 失败重试」机制完全失效，
 *   统计停摆几天都没人知道 —— 这正是统计类任务最常见的线上事故。
 *   所以「部分来源失败」也判为失败（但另外两个来源的数据已经正确写入了，重跑只覆盖不叠加）。
 */
@Component
public class StatDailyJob {

    private static final Logger log = LoggerFactory.getLogger(StatDailyJob.class);

    /** 区间分隔符：用 ~ 而不是 -，避免和日期的 - 冲突 */
    private static final String RANGE_SEPARATOR = "~";

    @Resource
    private StatDailyService statDailyService;

    /**
     * 日统计采集处理器。
     *
     * 方法签名必须是 public void 且无参 —— XXL-JOB 通过反射回调，
     * 参数一律从 XxlJobHelper.getJobParam() 取，加参数会导致注册失败。
     */
    @XxlJob("statDailyCollectHandler")
    public void statDailyCollect() {
        String param = XxlJobHelper.getJobParam();
        XxlJobHelper.log("统计采集任务开始，参数=[{}]", param == null ? "" : param);

        try {
            List<StatCollectResultVo> results = run(param);
            boolean allSuccess = results.stream().allMatch(r -> Boolean.TRUE.equals(r.getSuccess()));
            String summary = summarize(results);

            XxlJobHelper.log(summary);
            log.info("统计采集任务完成：{}", summary);

            if (allSuccess) {
                XxlJobHelper.handleSuccess(summary);
            } else {
                // 部分来源失败：数据已尽量写入，但要让调度中心把这次记为失败，触发告警/重试
                XxlJobHelper.handleFail(summary);
            }
        } catch (Exception e) {
            log.error("统计采集任务异常", e);
            XxlJobHelper.log("统计采集任务异常：{}", e.getMessage());
            XxlJobHelper.handleFail("统计采集任务异常：" + e.getMessage());
        }
    }

    /**
     * 解析参数并执行。
     */
    private List<StatCollectResultVo> run(String param) {
        String p = param == null ? "" : param.trim();
        LocalDate today = LocalDate.now();

        if (p.isEmpty() || "yesterday".equalsIgnoreCase(p)) {
            // 默认统计昨天：定时任务通常在凌晨触发，这一天已经完整结束
            return single(today.minusDays(1));
        }
        if ("today".equalsIgnoreCase(p)) {
            return single(today);
        }
        if (p.contains(RANGE_SEPARATOR)) {
            String[] parts = p.split(RANGE_SEPARATOR);
            if (parts.length != 2) {
                throw new IllegalArgumentException("区间参数格式应为 yyyy-MM-dd~yyyy-MM-dd：" + p);
            }
            return statDailyService.collectRange(parseDate(parts[0]), parseDate(parts[1]));
        }
        return single(parseDate(p));
    }

    private List<StatCollectResultVo> single(LocalDate day) {
        List<StatCollectResultVo> list = new ArrayList<>(1);
        list.add(statDailyService.collect(day));
        return list;
    }

    private LocalDate parseDate(String text) {
        try {
            return LocalDate.parse(text.trim());
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("日期格式应为 yyyy-MM-dd：" + text);
        }
    }

    /** 把多天结果压成一行日志，便于在调度中心一眼看完 */
    private String summarize(List<StatCollectResultVo> results) {
        int okDays = 0;
        int totalRows = 0;
        List<String> failedDays = new ArrayList<>();
        for (StatCollectResultVo r : results) {
            totalRows += r.getRowCount() == null ? 0 : r.getRowCount();
            if (Boolean.TRUE.equals(r.getSuccess())) {
                okDays++;
            } else {
                failedDays.add(r.getStatDate() + "(" + String.join("/", r.getFailedSources()) + ")");
            }
        }
        StringBuilder sb = new StringBuilder();
        sb.append("共 ").append(results.size()).append(" 天，成功 ").append(okDays)
                .append(" 天，写入/更新 ").append(totalRows).append(" 行");
        if (!failedDays.isEmpty()) {
            sb.append("；失败：").append(String.join("，", failedDays));
        }
        return sb.toString();
    }
}
