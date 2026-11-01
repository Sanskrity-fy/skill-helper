package com.skillhelper.service.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-10-21 10:05
 * @project skill-helper
 * @fileName TSkillInfoAddDto.java
 */
/**
 * 发布技能入参。
 *
 * 刻意【没有】userId 和 status 字段：
 * - userId 只能取自登录身份（UserContext），允许前端传等于让人越权发布到别人名下；
 * - status 由服务端固定为 0(待审核)，审核是管理端 skill:audit 的事，
 *   卖家自己不能一发布就上架。
 *
 * 【optimize_v2】新增交付三要素：交付内容 / 交付标准 / 交付周期。
 * 原来这些内容只能塞进 skillDesc，结果列表页没法展示「3 天交付」、
 * 也没法按周期筛选。拆成独立列之后，详情页和列表页各取所需。
 */
@Data
public class TSkillInfoAddDto {

    /*类目id*/
    @NotNull(message = "类目id不能为空")
    private Long categoryId;

    /*技能标题*/
    @NotBlank(message = "技能标题不能为空")
    @Size(max = 200, message = "技能标题不能超过200个字符")
    private String skillTitle;

    /*技能详情描述*/
    private String skillDesc;

    /*交付内容（可多条，用换行分隔，前端按行渲染成清单）*/
    @Size(max = 1000, message = "交付内容不能超过1000个字符")
    private String deliverContent;

    /*交付标准*/
    @Size(max = 500, message = "交付标准不能超过500个字符")
    private String deliverStandard;

    /*交付周期(天)：必须为正数，0 或负数没有业务含义*/
    private Integer deliverCycle;

    /*单价*/
    @NotNull(message = "单价不能为空")
    @DecimalMin(value = "0.01", message = "单价必须大于0")
    private BigDecimal price;

    /*封面图url（先调 POST /service/skill/uploadCover 拿到）*/
    private String coverImg;
}
