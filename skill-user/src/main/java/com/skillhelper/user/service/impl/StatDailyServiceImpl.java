package com.skillhelper.user.service.impl;

import com.skillhelper.common.exception.BizException;
import com.skillhelper.common.result.Result;
import com.skillhelper.common.result.ResultCode;
import com.skillhelper.common.stat.OrderStatVo;
import com.skillhelper.common.stat.SkillStatVo;
import com.skillhelper.common.stat.StatCollectResultVo;
import com.skillhelper.common.stat.StatSource;
import com.skillhelper.user.client.OrderStatClient;
import com.skillhelper.user.client.SkillStatClient;
import com.skillhelper.user.entity.TStatDaily;
import com.skillhelper.user.mapper.TStatDailyMapper;
import com.skillhelper.user.service.StatDailyService;
import com.skillhelper.user.vo.StatOverviewVo;
import com.skillhelper.user.vo.StatTrendVo;
import jakarta.annotation.Resource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName StatDailyServiceImpl.java
 */
/**
 * 统计汇总实现。
 *
 * 【为什么用户域不走 Feign】
 *   数据就在本服务的库里（user_db.t_user / t_user_role），
 *   再绕一次 HTTP 只会多一个失败点和几十毫秒延迟。
 *   「统一走 Feign」看起来对称，但对本地数据是纯粹的浪费。
 *
 * 【为什么失败不抛异常，而是降级成 collect_status=2】
 *   统计任务是「三个来源拼一个结果」，任何一个来源抖动都很正常。
 *   抛异常会让 XXL-JOB 把整次任务判定为失败，
 *   但另外两个来源其实已经写成功了 —— 重试整次任务反而增加无谓的负载。
 *   所以这里「能采多少采多少」，用返回值告诉调度中心「部分失败」，
 *   失败的来源下次调度会重新覆盖。
 */
@Service
public class StatDailyServiceImpl implements StatDailyService {

    private static final Logger log = LoggerFactory.getLogger(StatDailyServiceImpl.class);

    /** 一次补数最多 92 天（一个季度）：防止参数写错把两个服务和数据库一起打挂 */
    private static final int MAX_RANGE_DAYS = 92;

    private static final String DIM_ALL = "ALL";
    private static final String DIM_CATEGORY = "CATEGORY";

    /** 采集成功 / 部分来源失败，与 t_stat_daily.collect_status 取值一致 */
    private static final int COLLECT_OK = 1;
    private static final int COLLECT_FAIL = 2;

    @Resource
    private TStatDailyMapper statDailyMapper;

    @Resource
    private OrderStatClient orderStatClient;

    @Resource
    private SkillStatClient skillStatClient;

    /* ==================================================================
     * 采集入口
     * ================================================================== */

    @Override
    public StatCollectResultVo collect(LocalDate statDate) {
        if (statDate == null) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "统计日期不能为空");
        }
        LocalDate today = LocalDate.now();
        if (statDate.isAfter(today)) {
            // 允许统计「今天」（半天数据也有意义，手动补数时常用），但不能统计未来
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "不能统计未来日期：" + statDate);
        }

        long start = System.currentTimeMillis();
        List<String> failedSources = new ArrayList<>();
        int rowCount = 0;

        // ---- 用户域：本地库直接算 ----
        try {
            rowCount += collectUser(statDate);
        } catch (Exception e) {
            failedSources.add(StatSource.USER.name());
            log.error("用户域统计采集失败 statDate={}", statDate, e);
            markFailedQuietly(statDate, StatSource.USER, e);
        }

        // ---- 订单域：问 skill-order ----
        try {
            rowCount += collectOrder(statDate);
        } catch (Exception e) {
            failedSources.add(StatSource.ORDER.name());
            log.error("订单域统计采集失败 statDate={}", statDate, e);
            markFailedQuietly(statDate, StatSource.ORDER, e);
        }

        // ---- 技能域：问 skill-service ----
        try {
            rowCount += collectSkill(statDate);
        } catch (Exception e) {
            failedSources.add(StatSource.SKILL.name());
            log.error("技能域统计采集失败 statDate={}", statDate, e);
            markFailedQuietly(statDate, StatSource.SKILL, e);
        }

        StatCollectResultVo result = new StatCollectResultVo();
        result.setStatDate(statDate.toString());
        result.setRowCount(rowCount);
        result.setSuccess(failedSources.isEmpty());
        result.setFailedSources(failedSources);
        result.setCostMs(System.currentTimeMillis() - start);
        return result;
    }

    @Override
    public List<StatCollectResultVo> collectRange(LocalDate begin, LocalDate end) {
        if (begin == null || end == null) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "起止日期都不能为空");
        }
        if (begin.isAfter(end)) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "起始日期不能晚于结束日期");
        }
        long days = ChronoUnit.DAYS.between(begin, end) + 1;
        if (days > MAX_RANGE_DAYS) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(),
                    "一次最多补 " + MAX_RANGE_DAYS + " 天，本次请求 " + days + " 天");
        }
        List<StatCollectResultVo> results = new ArrayList<>();
        for (LocalDate day = begin; !day.isAfter(end); day = day.plusDays(1)) {
            results.add(collect(day));
        }
        return results;
    }

    /* ==================================================================
     * 三个域的采集
     * ================================================================== */

    /** 用户域：本地 user_db 直接算，不跨服务 */
    private int collectUser(LocalDate day) {
        LocalDateTime begin = day.atStartOfDay();
        LocalDateTime end = begin.plusDays(1);
        TStatDaily src = statDailyMapper.selectUserStat(begin, end);

        TStatDaily row = newRow(day, StatSource.USER, DIM_ALL, 0L);
        row.setNewUserCount(intOf(src == null ? null : src.getNewUserCount()));
        row.setNewProviderCount(intOf(src == null ? null : src.getNewProviderCount()));
        row.setTotalUserCount(intOf(src == null ? null : src.getTotalUserCount()));
        row.setTotalProviderCount(intOf(src == null ? null : src.getTotalProviderCount()));
        row.setCollectStatus(COLLECT_OK);
        statDailyMapper.upsert(row);
        return 1;
    }

    /** 订单域：从 skill-order 拉聚合值，再落库 */
    private int collectOrder(LocalDate day) {
        Result<List<OrderStatVo>> resp = orderStatClient.daily(day.toString());
        List<OrderStatVo> list = unwrap(resp, "skill-order");
        if (list == null || list.isEmpty()) {
            // 空列表不能当成「今天没订单」写 0：更可能是对方 SQL 写错或库没数据
            throw new IllegalStateException("skill-order 返回的统计结果为空");
        }
        int rows = 0;
        for (OrderStatVo vo : list) {
            String dimType = normalizeDimType(vo.getDimType());
            if (dimType == null) {
                continue;
            }
            TStatDaily row = newRow(day, StatSource.ORDER, dimType, longOf(vo.getDimId()));
            row.setOrderCount(intOf(vo.getOrderCount()));
            row.setPaidOrderCount(intOf(vo.getPaidOrderCount()));
            row.setFinishOrderCount(intOf(vo.getFinishOrderCount()));
            row.setGmv(decimalOf(vo.getGmv()));
            row.setTotalOrderCount(intOf(vo.getTotalOrderCount()));
            row.setTotalGmv(decimalOf(vo.getTotalGmv()));
            row.setCollectStatus(COLLECT_OK);
            statDailyMapper.upsert(row);
            // 计数按「行数」算，不累加 JDBC 返回值：
            // INSERT ... ON DUPLICATE KEY UPDATE 的返回值是 1(新插入) / 2(命重更新) / 0(值未变)，
            // 直接累加会让「重跑同一天」把 4 行报成 8 行，看起来像写重复了。
            rows++;
        }
        return rows;
    }

    /** 技能域：从 skill-service 拉聚合值，再落库 */
    private int collectSkill(LocalDate day) {
        Result<List<SkillStatVo>> resp = skillStatClient.daily(day.toString());
        List<SkillStatVo> list = unwrap(resp, "skill-service");
        if (list == null || list.isEmpty()) {
            throw new IllegalStateException("skill-service 返回的统计结果为空");
        }
        int rows = 0;
        for (SkillStatVo vo : list) {
            String dimType = normalizeDimType(vo.getDimType());
            if (dimType == null) {
                continue;
            }
            TStatDaily row = newRow(day, StatSource.SKILL, dimType, longOf(vo.getDimId()));
            row.setNewSkillCount(intOf(vo.getNewSkillCount()));
            row.setOnSaleSkillCount(intOf(vo.getOnSaleSkillCount()));
            row.setTotalSkillCount(intOf(vo.getTotalSkillCount()));
            row.setCollectStatus(COLLECT_OK);
            statDailyMapper.upsert(row);
            // 计数按「行数」算，不累加 JDBC 返回值：
            // INSERT ... ON DUPLICATE KEY UPDATE 的返回值是 1(新插入) / 2(命重更新) / 0(值未变)，
            // 直接累加会让「重跑同一天」把 4 行报成 8 行，看起来像写重复了。
            rows++;
        }
        return rows;
    }

    /**
     * 标记某个来源某天采集失败。
     *
     * 只写 collect_status / fail_reason，不动任何指标列 ——
     * 这样「昨天采到了、今天重跑失败」时昨天的正确数据不会被清零。
     * 这里刻意吞掉异常：标记失败的动作本身再失败，也不该盖住原始的业务异常。
     */
    private void markFailedQuietly(LocalDate day, StatSource source, Exception cause) {
        try {
            String reason = cause.getClass().getSimpleName() + ": " + cause.getMessage();
            if (reason.length() > 480) {
                reason = reason.substring(0, 480);
            }
            statDailyMapper.markFailed(day, source.name(), reason);
        } catch (Exception e) {
            log.warn("标记统计采集失败时又出错 day={} source={}", day, source, e);
        }
    }

    /* ==================================================================
     * 读侧：看板 & 趋势
     * ================================================================== */

    @Override
    public StatOverviewVo overview() {
        List<TStatDaily> latest = statDailyMapper.selectLatestAll();
        StatOverviewVo vo = new StatOverviewVo();
        Map<String, Integer> collectStatus = new LinkedHashMap<>();
        List<String> missingSources = new ArrayList<>();

        LocalDate latestDate = null;
        for (TStatDaily row : latest) {
            StatSource source = StatSource.getByCode(row.getSourceService());
            if (source == null) {
                continue;
            }
            collectStatus.put(source.name(), intOf(row.getCollectStatus()));
            if (intOf(row.getCollectStatus()) == COLLECT_FAIL) {
                missingSources.add(source.name());
            }
            // 统计日期取三个来源里最新的那天，代表"看板数据截止到哪天"
            if (row.getStatDate() != null && (latestDate == null || row.getStatDate().isAfter(latestDate))) {
                latestDate = row.getStatDate();
            }
            switch (source) {
                case USER -> {
                    vo.setTotalUserCount(intOf(row.getTotalUserCount()));
                    vo.setTotalProviderCount(intOf(row.getTotalProviderCount()));
                    vo.setNewUserCount(intOf(row.getNewUserCount()));
                    vo.setNewProviderCount(intOf(row.getNewProviderCount()));
                }
                case ORDER -> {
                    vo.setTotalOrderCount(intOf(row.getTotalOrderCount()));
                    vo.setTotalGmv(decimalOf(row.getTotalGmv()));
                    vo.setOrderCount(intOf(row.getOrderCount()));
                    vo.setFinishOrderCount(intOf(row.getFinishOrderCount()));
                    vo.setGmv(decimalOf(row.getGmv()));
                }
                case SKILL -> {
                    vo.setTotalSkillCount(intOf(row.getTotalSkillCount()));
                    vo.setOnSaleSkillCount(intOf(row.getOnSaleSkillCount()));
                    vo.setNewSkillCount(intOf(row.getNewSkillCount()));
                }
                default -> {
                    // 不应发生：枚举新增来源后这里要同步补分支
                }
            }
        }

        vo.setStatDate(latestDate == null ? null : latestDate.toString());
        vo.setSourceCollectStatus(collectStatus);
        vo.setMissingSources(missingSources);
        return vo;
    }

    @Override
    public List<StatTrendVo> trend(String sourceCode, String dimType, Long dimId,
                                   LocalDate begin, LocalDate end) {
        StatSource source = StatSource.getByCode(sourceCode);
        if (source == null) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(),
                    "未知的统计来源：" + sourceCode + "（可选 USER / ORDER / SKILL）");
        }
        String normalizedDim = normalizeDimType(dimType);
        if (normalizedDim == null) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(),
                    "未知的统计维度：" + dimType + "（可选 ALL / CATEGORY）");
        }
        if (begin == null || end == null) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "起止日期都不能为空");
        }
        if (begin.isAfter(end)) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "起始日期不能晚于结束日期");
        }

        List<TStatDaily> rows = statDailyMapper.selectTrend(source.name(), normalizedDim, dimId, begin, end);
        List<StatTrendVo> result = new ArrayList<>(rows.size());
        for (TStatDaily row : rows) {
            StatTrendVo vo = new StatTrendVo();
            vo.setDimId(row.getDimId());
            vo.setStatDate(row.getStatDate() == null ? null : row.getStatDate().toString());
            vo.setCollectStatus(intOf(row.getCollectStatus()));
            // 每个域的主指标不同，这里统一成「count + amount」两列，前端画图不用关心来源
            switch (source) {
                case USER -> {
                    vo.setCount(intOf(row.getNewUserCount()));
                    vo.setAmount(BigDecimal.ZERO);
                }
                case ORDER -> {
                    vo.setCount(intOf(row.getOrderCount()));
                    vo.setAmount(decimalOf(row.getGmv()));
                }
                case SKILL -> {
                    vo.setCount(intOf(row.getNewSkillCount()));
                    vo.setAmount(BigDecimal.ZERO);
                }
                default -> {
                    vo.setCount(0);
                    vo.setAmount(BigDecimal.ZERO);
                }
            }
            result.add(vo);
        }
        return result;
    }

    /* ==================================================================
     * 工具
     * ================================================================== */

    private TStatDaily newRow(LocalDate day, StatSource source, String dimType, long dimId) {
        TStatDaily row = new TStatDaily();
        row.setStatDate(day);
        row.setSourceService(source.name());
        row.setDimType(dimType);
        row.setDimId(dimId);
        return row;
    }

    /** 只接受 ALL / CATEGORY；其它值丢弃，避免脏维度写进唯一键 */
    private String normalizeDimType(String dimType) {
        if (dimType == null) {
            return null;
        }
        String v = dimType.trim().toUpperCase();
        if (DIM_ALL.equals(v) || DIM_CATEGORY.equals(v)) {
            return v;
        }
        return null;
    }

    /**
     * 解 Feign 返回的 Result 信封。
     *
     * 显式判 code 而不是直接 getData()：
     * 对方服务抛业务异常时会返回 code=500 + data=null，
     * 直接取 data 会得到 null，后面要么 NPE 要么被当成"今天没数据"写 0 —— 两种都很隐蔽。
     */
    private <T> T unwrap(Result<T> resp, String serviceName) {
        if (resp == null) {
            throw new IllegalStateException(serviceName + " 返回了 null");
        }
        if (resp.getCode() == null || resp.getCode() != 200) {
            throw new IllegalStateException(serviceName + " 返回错误：code=" + resp.getCode()
                    + ", msg=" + resp.getMsg());
        }
        return resp.getData();
    }

    private int intOf(Integer value) {
        return value == null ? 0 : value;
    }

    private long longOf(Long value) {
        return value == null ? 0L : value;
    }

    private BigDecimal decimalOf(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
