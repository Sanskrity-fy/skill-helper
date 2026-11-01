package com.skillhelper.service.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @project skill-helper
 * @fileName TSkillCommentHideDto.java
 */
/**
 * 管理端屏蔽/恢复评价入参（需要 comment:manage 权限码）。
 *
 * 【屏蔽为什么不复用「删除」】
 * 需求原文：「对含违规信息的评价执行删除或屏蔽，删除须填写理由并保留原始记录」。
 * 所以：
 *   - 屏蔽（hidden=true）：status 改 2，写 hide_reason / hide_by / hide_time。
 *     原文一行不动，管理员随时能翻出来核查，用户侧看不到也查不到评分贡献。
 *   - 本项目不提供「物理删除评价」的接口。
 *     真删除会让「这条评价为什么消失」变成无法回答的问题，
 *     而屏蔽已经完全满足业务需要。
 *
 * 理由必填也是刻意的：没有理由的屏蔽，事后无法向用户/监管解释。
 */
@Data
public class TSkillCommentHideDto {

    /*评价id*/
    @NotNull(message = "评价id不能为空")
    private Long commentId;

    /*true=屏蔽，false=恢复展示（撤销屏蔽）*/
    @NotNull(message = "操作类型不能为空")
    private Boolean hidden;

    /**
     * 屏蔽理由。
     * 屏蔽（hidden=true）时必填；恢复时忽略。
     * 条件必填用 Service 校验，注解做不了。
     */
    @Size(max = 500, message = "屏蔽理由不能超过500个字符")
    private String hideReason;
}
