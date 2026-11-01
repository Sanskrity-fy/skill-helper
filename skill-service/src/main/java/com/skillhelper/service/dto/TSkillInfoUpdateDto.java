package com.skillhelper.service.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-10-21 10:06
 * @project skill-helper
 * @fileName TSkillInfoUpdateDto.java
 */
/**
 * 修改技能入参（部分更新：只改传了值的字段）。
 *
 * 同样没有 userId：技能归属不可改，想改归属只能删了重发。
 *
 * status：见 SkillStatusEnum（0待审核 1审核通过(上架) 2已下架 3审核驳回）。
 * 卖家能做的迁移只有两种：
 * <pre>
 *   1 上架   -> 2 已下架      （主动下架）
 *   2 已下架 -> 0 待审核      （重新提交审核）
 *   3 驳回   -> 0 待审核      （改完内容重提）
 * </pre>
 * 直接改成 1(上架) 会被 Service 拒绝 —— 上架只能由管理端审核（skill:audit）产生，
 * 否则这个字段就是绕过审核的后门。
 *
 * 【optimize_v2】新增交付三要素，与 AddDto 保持一致。
 * 注意「驳回后修改」这条链路：卖家改完内容再传 status=0 重提，
 * 服务端会同时清空 reject_reason 并写一条 RESUBMIT 审核流水。
 */
@Data
public class TSkillInfoUpdateDto {

    /*主键id*/
    @NotNull(message = "技能id不能为空")
    private Long id;

    /*类目id*/
    private Long categoryId;

    /*技能标题*/
    @Size(max = 200, message = "技能标题不能超过200个字符")
    private String skillTitle;

    /*技能详情描述*/
    private String skillDesc;

    /*交付内容*/
    @Size(max = 1000, message = "交付内容不能超过1000个字符")
    private String deliverContent;

    /*交付标准*/
    @Size(max = 500, message = "交付标准不能超过500个字符")
    private String deliverStandard;

    /*交付周期(天)*/
    private Integer deliverCycle;

    /*单价*/
    @DecimalMin(value = "0.01", message = "单价必须大于0")
    private BigDecimal price;

    /*封面图url；换图时服务端会删掉旧图*/
    private String coverImg;

    /*状态：受状态机限制，卖家不能直接置为上架*/
    private Integer status;
}
