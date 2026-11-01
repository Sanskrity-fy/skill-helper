package com.skillhelper.service.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TSkillCommentStatVo.java
 */
/**
 * 评价统计（技能详情页顶部的「4.8 分 / 235 条评价 / 五星分布」）。
 *
 * 【为什么用一次 GROUP BY 而不是在 t_skill_info 上再冗余 5 个星级的列】
 * 星级分布只用于详情页展示，不参与排序。技能详情页的并发远低于市场列表，
 * 一次 `GROUP BY score WHERE skill_id=? AND status=1` 走 idx_skill_show
 * 已经足够快，没必要为了它再往 t_skill_info 上加 5 列（那是纯写放大）。
 *
 * 如果将来单个技能评价超过几千条、详情页明显变慢，再把星级分布冗余进
 * t_skill_info 也不迟 —— 现在做属于过度设计。
 *
 * avgScore / totalCount 优先取 t_skill_info 上的冗余值（与列表页保持一致），
 * 只有分布才现场聚合，避免出现「列表显示 4.8、详情显示 4.79」这种自相矛盾。
 */
@Data
public class TSkillCommentStatVo {

    /*综合评分（取自 t_skill_info.rating_avg，与市场列表同源）*/
    private BigDecimal avgScore;

    /*评价总条数（取自 t_skill_info.rating_count）*/
    private Integer totalCount;

    /*五星分布：index 0 => 1星，index 4 => 5星；无评价时全 0*/
    private List<Integer> scoreDistribution;

    /*好评率(%)：4星及以上占比，前端直接展示*/
    private BigDecimal positiveRate;
}
