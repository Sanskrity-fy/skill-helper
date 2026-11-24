package com.skillhelper.common.stat;

import lombok.Data;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName SkillStatVo.java
 */
/**
 * 技能域的日统计结果（skill-service 算出来 -> skill-user 汇总落库）。
 *
 * 口径：
 *   - ALL 行：
 *       newSkillCount     当日新增技能数（含待审核、已下架，只要没被逻辑删除）
 *       onSaleSkillCount  当日时点上架技能数（status=1 且所属类目启用未删除）
 *       totalSkillCount   累计技能数（未删除）
 *   - CATEGORY 行：
 *       newSkillCount     该类目当日新增数
 *       onSaleSkillCount  该类目当天在架数
 *       totalSkillCount   该类目累计未删除技能数
 *
 * 【为什么 onSaleSkillCount 要带上类目状态】
 *   市场的可见口径是「技能 status=1 且类目 status=1 且类目未删除」
 *   （见 TSkillInfoMapper.xml 的 marketWhere）。
 *   如果统计只数 status=1，运营会看到「上架 100 个」但市场只搜出 80 个，
 *   差额全是禁用类目下的技能 —— 这种对不上的数字在答辩现场是解释不清的。
 *   所以统计口径必须和市场查询口径严格一致。
 */
@Data
public class SkillStatVo {

    /** 维度类型：ALL / CATEGORY */
    private String dimType;

    /** 维度id：ALL 为 0，CATEGORY 为 category_id */
    private Long dimId;

    /** 当日新增技能数 */
    private Integer newSkillCount;

    /** 当日时点上架技能数（含类目可用校验） */
    private Integer onSaleSkillCount;

    /** 累计技能数（未删除） */
    private Integer totalSkillCount;
}
