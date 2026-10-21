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
 * status：0 待审核 / 1 上架 / 2 下架，卖家可以上下架自己的技能；
 * 真正的「审核通过」按约定归管理端（skill:audit），这里只做值域校验，不拦来源。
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

    /*单价*/
    @DecimalMin(value = "0.01", message = "单价必须大于0")
    private BigDecimal price;

    /*封面图url；换图时服务端会删掉旧图*/
    private String coverImg;

    /*状态(0待审核 1上架 2下架)*/
    private Integer status;
}
