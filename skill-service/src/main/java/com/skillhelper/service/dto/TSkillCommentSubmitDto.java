package com.skillhelper.service.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TSkillCommentSubmitDto.java
 */
/**
 * 提交评价入参。
 *
 * 【为什么没有 skillId / sellerUserId / orderNo】
 * 这三个值都必须由订单侧（skill-order 的内部接口）权威带出：
 *   - 让前端传 sellerUserId，买家就能把差评挂到任意服务商头上；
 *   - 让前端传 skillId，可以把评价挂到没买过的技能上刷分。
 * 所以请求体里只有「哪一单」+「打几分」+「写了什么」，
 * 其余字段服务端从 EvaluateCheckVo 里取。
 *
 * 同理也没有 fromUserId：评价人 = 当前登录用户，且必须等于该订单的买家。
 * isAnonymous 允许前端传，它只影响展示，不构成越权。
 */
@Data
public class TSkillCommentSubmitDto {

    /*订单号（业务唯一，比订单主键更适合给前端用）*/
    @NotBlank(message = "订单号不能为空")
    @Size(max = 64, message = "订单号过长")
    private String orderNo;

    /**
     * 被评价的服务商id。
     *
     * 一单多卖家时，同一个订单里每个服务商各评一次，所以必须指定评的是谁。
     * 这个值不会直接落库 —— 服务端会先验证「该服务商确实在这个订单里」，
     * 再从订单明细里取出真实的 sellerUserId 和 skillId。
     */
    @NotNull(message = "被评价的服务商id不能为空")
    private Long sellerUserId;

    /*评分1-5*/
    @NotNull(message = "评分不能为空")
    @Min(value = 1, message = "评分最低1分")
    @Max(value = 5, message = "评分最高5分")
    private Integer score;

    /*评价内容*/
    @Size(max = 2000, message = "评价内容不能超过2000个字符")
    private String commentContent;

    /*0实名 1匿名*/
    private Integer isAnonymous;
}
